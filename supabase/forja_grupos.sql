-- Forja · Grupos con racha compartida, meta semanal y comodín.
-- Igual que el resto: solo funciones que validan id y clave; las tablas tienen RLS sin políticas.
-- El grupo ve si entrenaste o descansabas cada día de la semana, tu racha y lo que compartes. Nada de peso, salud, ánimo ni comidas.

alter table public.profiles add column if not exists plan int[] not null default '{}';   -- días de la semana en que sueles entrenar (1 = lunes)

create table if not exists public.groups (
  id uuid primary key default gen_random_uuid(),
  code text unique not null,
  name text not null,
  color text not null default '#D2431B',
  rule text not null default 'half' check (rule in ('half', 'all', 'one')),
  goal int check (goal between 1 and 84),                 -- null: se calcula sola con los planes de todos
  owner uuid references public.profiles(id) on delete set null,
  streak int not null default 0,
  best int not null default 0,
  settled date not null,                                  -- último día cerrado: ya no cambia
  hidden boolean not null default false,
  created_at timestamptz not null default now()
);
create index if not exists groups_owner_idx on public.groups(owner);

create table if not exists public.group_members (
  group_id uuid not null references public.groups(id) on delete cascade,
  profile_id uuid not null references public.profiles(id) on delete cascade,
  since date not null,
  joined_at timestamptz not null default now(),
  primary key (group_id, profile_id)
);
create index if not exists group_members_profile_idx on public.group_members(profile_id);

create table if not exists public.group_days (
  group_id uuid not null references public.groups(id) on delete cascade,
  day date not null,
  status text not null check (status in ('done', 'saved', 'missed', 'rest')),
  primary key (group_id, day)
);

-- y: entrenó, y le tocaba · x: entrenó en un día libre · r: descanso · m: le tocaba y no entrenó
create table if not exists public.member_days (
  profile_id uuid not null references public.profiles(id) on delete cascade,
  day date not null,
  state text not null check (state in ('y', 'x', 'r', 'm')),
  primary key (profile_id, day)
);

alter table public.events add column if not exists group_id uuid references public.groups(id) on delete cascade;  -- solo lo ve ese grupo
create index if not exists events_group_idx on public.events(group_id) where group_id is not null;
alter table public.reports add column if not exists about_group uuid references public.groups(id) on delete set null;
create index if not exists reports_about_group_idx on public.reports(about_group);
alter table public.reports drop constraint if exists reports_kind_check;
alter table public.reports add constraint reports_kind_check check (kind in ('perfil', 'comida', 'problema', 'error', 'datos', 'grupo'));

alter table public.groups enable row level security;
alter table public.group_members enable row level security;
alter table public.group_days enable row level security;
alter table public.member_days enable row level security;
revoke all on table public.groups, public.group_members, public.group_days, public.member_days from public, anon, authenticated;

-- Un grupo sin nadie se borra; si se va quien lo creó, queda a cargo la persona más antigua.
create or replace function public.forja_group_care() returns trigger
language plpgsql security definer set search_path = public as $$
begin
  if not exists (select 1 from group_members where group_id = old.group_id) then
    delete from groups where id = old.group_id;
  else
    update groups g set owner = (select m.profile_id from group_members m where m.group_id = g.id order by m.joined_at, m.profile_id limit 1)
    where g.id = old.group_id and not exists (select 1 from group_members m where m.group_id = g.id and m.profile_id = g.owner);
  end if;
  if not exists (select 1 from group_members where profile_id = old.profile_id) then
    delete from member_days where profile_id = old.profile_id;   -- sin grupos, los días ya no hacen falta
  end if;
  return null;
end $$;
drop trigger if exists forja_group_care on public.group_members;
create trigger forja_group_care after delete on public.group_members for each row execute function public.forja_group_care();

-- ───────── Quién puede ver a quién ─────────
create or replace function public.forja_blocked_pair(p_a uuid, p_b uuid) returns boolean
language sql stable security definer set search_path = public as $$
  select exists (select 1 from blocks where (who = p_a and other = p_b) or (who = p_b and other = p_a))
$$;

create or replace function public.forja_groupmate(p_a uuid, p_b uuid) returns boolean
language sql stable security definer set search_path = public as $$
  select exists (select 1 from group_members x join group_members y on y.group_id = x.group_id where x.profile_id = p_a and y.profile_id = p_b)
$$;

-- Amigos o compañeros de grupo, sin bloqueos de por medio.
create or replace function public.forja_knows(p_a uuid, p_b uuid) returns boolean
language sql stable security definer set search_path = public as $$
  select (forja_is_friend(p_a, p_b) or forja_groupmate(p_a, p_b)) and not forja_blocked_pair(p_a, p_b)
$$;

-- ───────── La racha del grupo ─────────
-- Quien lleva 10 días sin entrenar queda en pausa y no le resta al grupo. Vuelve a contar apenas entrena.
create or replace function public.forja_group_day(p_group uuid, p_rule text, p_day date, out status text, out trained int, out need int)
language sql stable security definer set search_path = public as $$
  with s as (
    select coalesce(d.state, case when extract(isodow from p_day)::int = any(p.plan) then 'm' else 'r' end) as state,
      m.since <= p_day - 10 and not exists (select 1 from member_days h where h.profile_id = p.id and h.state in ('y', 'x') and h.day between p_day - 10 and p_day) as paused
    from group_members m join profiles p on p.id = m.profile_id
    left join member_days d on d.profile_id = p.id and d.day = p_day
    where m.group_id = p_group and m.since <= p_day
  ), n as (
    select count(*) filter (where not paused) as active, count(*) filter (where state in ('y', 'x')) as trained,
      count(*) filter (where state in ('y', 'm') and not paused) as due, count(*) filter (where state = 'm' and not paused) as missing
    from s
  )
  select case
      when active = 0 then 'missed'
      when trained = 0 and due = 0 then 'rest'
      when trained >= 1 and (p_rule = 'one' or (p_rule = 'all' and missing = 0) or (p_rule = 'half' and trained >= ceil(due / 2.0))) then 'done'
      else 'missed' end,
    trained::int,
    case when due = 0 then 1 when p_rule = 'one' then 1 when p_rule = 'all' then greatest(1, trained + missing)::int else greatest(1, ceil(due / 2.0))::int end
  from n
$$;

-- Cierra los días con dos días de margen, para que alcance a llegar lo que se hizo sin internet. Ayer y hoy se calculan al momento.
-- Comodín: uno por semana (lunes a domingo). Si un día no llegan, salva la racha, que ni sube ni se corta.
create or replace function public.forja_group_state(p_group uuid, p_today date, out streak int, out best int, out saved_on date, out status text, out trained int, out need int)
language plpgsql security definer set search_path = public as $$
declare g groups; d date; r record; v_status text; v_close date := forja_today() - 2; v_saved date;
begin
  select * into g from groups where id = p_group for update;
  if g.settled < v_close - 40 then g.settled := v_close - 40; g.streak := 0; end if;   -- nadie lo abrió en mucho tiempo
  streak := g.streak; best := g.best;
  select max(x.day) into v_saved from group_days x where x.group_id = p_group and x.status = 'saved';
  d := g.settled + 1;
  while d < p_today loop
    select * into r from forja_group_day(p_group, g.rule, d);
    v_status := r.status;
    if v_status = 'missed' and streak > 0 and (v_saved is null or date_trunc('week', v_saved) <> date_trunc('week', d)) then v_status := 'saved'; v_saved := d; end if;
    streak := case v_status when 'done' then streak + 1 when 'missed' then 0 else streak end;
    best := greatest(best, streak);
    if d <= v_close then
      insert into group_days(group_id, day, status) values (p_group, d, v_status) on conflict do nothing;
      update groups set settled = d, streak = forja_group_state.streak, best = forja_group_state.best where id = p_group;
    end if;
    d := d + 1;
  end loop;
  select * into r from forja_group_day(p_group, g.rule, p_today);
  status := r.status; trained := r.trained; need := r.need;
  if status = 'done' and g.settled < p_today then streak := streak + 1; best := greatest(best, streak); end if;
  saved_on := case when date_trunc('week', v_saved) = date_trunc('week', p_today) then v_saved end;
  delete from group_days x where x.group_id = p_group and x.day < p_today - 400;
end $$;

-- ───────── Lo que llama la app ─────────
-- El día lo pone el teléfono, con un día de margen por los husos horarios.
create or replace function public.forja_local_day(p_day date) returns date language sql stable set search_path = public as $$
  select case when p_day between forja_today() - 1 and forja_today() + 1 then p_day else forja_today() end
$$;

create or replace function public.forja_group_create(p_id uuid, p_secret text, p_name text, p_color text, p_rule text, p_day date default null) returns uuid
language plpgsql security definer set search_path = public, extensions as $$
declare v_code text; v_id uuid; v_day date := forja_local_day(p_day); v_abc text := '23456789ABCDEFGHJKMNPQRSTUVWXYZ'; v_raw bytea;
begin
  if not forja_auth(p_id, p_secret) then raise exception 'no autorizado'; end if;
  if length(trim(coalesce(p_name, ''))) = 0 then raise exception 'nombre requerido'; end if;
  perform 1 from profiles where id = p_id for update;
  if (select count(*) from group_members where profile_id = p_id) >= 5 then raise exception 'muchos grupos'; end if;
  loop
    v_raw := extensions.gen_random_bytes(6);
    v_code := 'GRUPO-' || (select string_agg(substr(v_abc, get_byte(v_raw, i) % 31 + 1, 1), '') from generate_series(0, 5) i);
    exit when not exists (select 1 from groups where code = v_code);
  end loop;
  insert into groups(code, name, color, rule, owner, settled)
  values (v_code, left(trim(p_name), 24), case when p_color ~ '^#[0-9A-Fa-f]{6}$' then p_color else '#D2431B' end, case when p_rule in ('half', 'all', 'one') then p_rule else 'half' end, p_id, v_day - 1)
  returning id into v_id;
  insert into group_members(group_id, profile_id, since) values (v_id, p_id, v_day);
  insert into events(profile_id, kind, text, group_id) values (p_id, 'group', 'creó el grupo.', v_id);
  return v_id;
end $$;

create or replace function public.forja_group_join(p_id uuid, p_secret text, p_code text, p_day date default null) returns uuid
language plpgsql security definer set search_path = public as $$
declare g groups;
begin
  if not forja_auth(p_id, p_secret) then raise exception 'no autorizado'; end if;
  perform 1 from profiles where id = p_id for update;
  select * into g from groups where code = upper(trim(p_code)) for update;
  if g.id is null then raise exception 'grupo no encontrado'; end if;
  if exists (select 1 from group_members where group_id = g.id and profile_id = p_id) then return g.id; end if;
  if (select count(*) from group_members where group_id = g.id) >= 12 then raise exception 'grupo lleno'; end if;
  if (select count(*) from group_members where profile_id = p_id) >= 5 then raise exception 'muchos grupos'; end if;
  insert into group_members(group_id, profile_id, since) values (g.id, p_id, forja_local_day(p_day));
  insert into events(profile_id, kind, text, group_id) values (p_id, 'group', 'se unió al grupo.', g.id);
  return g.id;
end $$;

-- Solo quien está a cargo. p_goal = 0 vuelve a la meta automática.
create or replace function public.forja_group_edit(p_id uuid, p_secret text, p_group uuid, p_name text default null, p_color text default null, p_rule text default null, p_goal int default null) returns void
language plpgsql security definer set search_path = public as $$
begin
  if not forja_auth(p_id, p_secret) then raise exception 'no autorizado'; end if;
  update groups set
    name = left(coalesce(nullif(trim(p_name), ''), name), 24),
    color = case when p_color ~ '^#[0-9A-Fa-f]{6}$' then p_color else color end,
    rule = case when p_rule in ('half', 'all', 'one') then p_rule else rule end,
    goal = case when p_goal is null then goal when p_goal = 0 then null else least(84, greatest(1, p_goal)) end
  where id = p_group and owner = p_id;
  if not found then raise exception 'no estas a cargo'; end if;
end $$;

-- Sin p_member, te vas tú. Con p_member, quien está a cargo saca a esa persona y el código cambia, para que no vuelva con el antiguo.
create or replace function public.forja_group_leave(p_id uuid, p_secret text, p_group uuid, p_member uuid default null) returns void
language plpgsql security definer set search_path = public, extensions as $$
declare v_abc text := '23456789ABCDEFGHJKMNPQRSTUVWXYZ'; v_raw bytea := extensions.gen_random_bytes(6);
begin
  if not forja_auth(p_id, p_secret) then raise exception 'no autorizado'; end if;
  if p_member is not null and p_member <> p_id then
    if not exists (select 1 from groups where id = p_group and owner = p_id) then raise exception 'no estas a cargo'; end if;
    update groups set code = 'GRUPO-' || (select string_agg(substr(v_abc, get_byte(v_raw, i) % 31 + 1, 1), '') from generate_series(0, 5) i) where id = p_group;
  end if;
  delete from events where group_id = p_group and profile_id = coalesce(p_member, p_id);
  delete from group_members where group_id = p_group and profile_id = coalesce(p_member, p_id);
end $$;

-- Tus días para los grupos: {"2027-01-04": "y", …}. Solo se guardan si estás en algún grupo, y se borran a los 60 días.
create or replace function public.forja_days(p_id uuid, p_secret text, p_plan int[], p_days jsonb) returns void
language plpgsql security definer set search_path = public as $$
begin
  if not forja_auth(p_id, p_secret) then raise exception 'no autorizado'; end if;
  if not exists (select 1 from group_members where profile_id = p_id) then return; end if;
  update profiles set plan = coalesce((select array_agg(distinct x order by x) from unnest(p_plan) x where x between 1 and 7), '{}') where id = p_id;
  insert into member_days(profile_id, day, state)
  select p_id, k::date, v from jsonb_each_text(p_days) t(k, v)
  where k ~ '^\d{4}-\d{2}-\d{2}$' and v in ('y', 'x', 'r', 'm') and k::date between forja_today() - 14 and forja_today() + 1
  on conflict (profile_id, day) do update set state = excluded.state where member_days.state <> excluded.state;
  delete from member_days where profile_id = p_id and day < forja_today() - 60;
end $$;

create or replace function public.forja_groups(p_id uuid, p_secret text, p_day date default null, p_photos boolean default true) returns json
language plpgsql security definer set search_path = public as $$
declare v_day date := forja_local_day(p_day); v_mon date; g groups; s record; v_out jsonb := '[]'; v_members jsonb; v_feed jsonb; v_auto int; v_week int; v_last int;
begin
  if not forja_auth(p_id, p_secret) then raise exception 'no autorizado'; end if;
  v_mon := date_trunc('week', v_day)::date;
  for g in select x.* from groups x join group_members m on m.group_id = x.id where m.profile_id = p_id order by m.joined_at loop
    select * into s from forja_group_state(g.id, v_day);
    select count(*) filter (where d.day >= v_mon), count(*) filter (where d.day < v_mon) into v_week, v_last
      from group_members m join member_days d on d.profile_id = m.profile_id and d.day >= greatest(m.since, v_mon - 7) and d.day <= v_day and d.state in ('y', 'x') where m.group_id = g.id;
    with base as (
      select p.*, m.since, m.joined_at as jat, forja_blocked_pair(p_id, p.id) as shut,
        m.since <= v_day - 10 and not exists (select 1 from member_days h where h.profile_id = p.id and h.state in ('y', 'x') and h.day between v_day - 10 and v_day) as paused
      from group_members m join profiles p on p.id = m.profile_id where m.group_id = g.id
    )
    select jsonb_agg(jsonb_build_object(
        'id', b.id, 'me', b.id = p_id, 'owner', b.id = g.owner, 'paused', b.paused, 'blocked', b.shut, 'friend', forja_is_friend(p_id, b.id),
        'name', case when b.shut then 'Alguien del grupo' when b.hidden then 'Perfil en revisión' else b.name end,
        'color', case when b.shut then '#7D7E8A' else b.color end,
        'photo', case when p_photos and not b.shut and not b.hidden then b.photo else '' end,
        'streak', b.streak,
        -- Lunes a domingo. «.» es un día que aún no llega o antes de entrar al grupo.
        'week', (select string_agg(case
            when v_mon + i < b.since then '.'
            when d.state is not null and v_mon + i <= v_day then d.state
            when (i + 1) = any(b.plan) then case when v_mon + i < v_day then 'm' else '.' end
            else 'r' end, '' order by i)
          from generate_series(0, 6) i left join member_days d on d.profile_id = b.id and d.day = v_mon + i),
        'cheered', exists (select 1 from nudges n where n.from_id = p_id and n.to_id = b.id and n.kind = 'animo' and n.day = forja_today())
      ) order by (b.id = p_id) desc, b.jat),
      greatest(3, round(0.8 * coalesce(sum(cardinality(b.plan)) filter (where not b.paused), 0)))::int
      into v_members, v_auto from base b;
    -- Lo del grupo y lo que cada quien ya comparte al entrenar. Los días perfectos quedan fuera porque hablan de comida.
    select coalesce(jsonb_agg(to_jsonb(x) order by x.created_at desc), '[]') into v_feed from (
      select e.id, e.profile_id, e.kind, e.text, e.created_at,
        (select count(*) from reactions r where r.event_id = e.id and r.kind = 'vamos') as vamos,
        (select count(*) from reactions r where r.event_id = e.id and r.kind = 'punos') as punos,
        (select count(*) from reactions r where r.event_id = e.id and r.kind = 'fuego') as fuego,
        coalesce((select json_agg(r.kind) from reactions r where r.event_id = e.id and r.profile_id = p_id), '[]'::json) as mine
      from events e join group_members m on m.profile_id = e.profile_id and m.group_id = g.id
      where (e.group_id = g.id or (e.group_id is null and e.kind in ('train', 'level', 'avance', 'skill'))) and e.created_at >= m.joined_at and e.created_at > now() - interval '8 days'
        and not forja_blocked_pair(p_id, e.profile_id)
      order by e.created_at desc limit 25) x;
    v_out := v_out || jsonb_build_object(
      'id', g.id, 'code', g.code, 'name', case when g.hidden then 'Grupo en revisión' else g.name end, 'color', g.color, 'rule', g.rule,
      'goal', coalesce(g.goal, v_auto), 'goal_auto', g.goal is null, 'mine', g.owner = p_id,
      'streak', s.streak, 'best', s.best, 'saved_on', s.saved_on, 'status', s.status, 'trained', s.trained, 'need', s.need,
      'week_total', v_week, 'last_total', v_last, 'members', v_members, 'feed', v_feed);
  end loop;
  return v_out;
end $$;

-- ───────── Lo que ya existía, ahora también para compañeros de grupo ─────────
create or replace function public.forja_feed(p_id uuid, p_secret text) returns json
language plpgsql security definer set search_path = public as $$
begin
  if not forja_auth(p_id, p_secret) then raise exception 'no autorizado'; end if;
  return coalesce((
    select json_agg(row_to_json(x) order by x.created_at desc) from (
      select e.id, e.profile_id, e.kind, e.text, e.created_at,
        (select count(*) from reactions r where r.event_id = e.id and r.kind = 'vamos') as vamos,
        (select count(*) from reactions r where r.event_id = e.id and r.kind = 'punos') as punos,
        (select count(*) from reactions r where r.event_id = e.id and r.kind = 'fuego') as fuego,
        coalesce((select json_agg(r.kind) from reactions r where r.event_id = e.id and r.profile_id = p_id), '[]'::json) as mine
      from events e
      where e.group_id is null and (e.profile_id = p_id or forja_is_friend(p_id, e.profile_id))
      order by e.created_at desc
      limit 40
    ) x
  ), '[]'::json);
end $$;

create or replace function public.forja_react(p_id uuid, p_secret text, p_event bigint, p_kind text) returns void
language plpgsql security definer set search_path = public as $$
declare e events;
begin
  if not forja_auth(p_id, p_secret) then raise exception 'no autorizado'; end if;
  if p_kind not in ('vamos', 'punos', 'fuego') then raise exception 'reaccion invalida'; end if;
  select * into e from events where id = p_event;
  if e.id is null or (e.profile_id <> p_id and not forja_knows(p_id, e.profile_id))
    or (e.group_id is not null and not exists (select 1 from group_members where group_id = e.group_id and profile_id = p_id))
    or (e.kind = 'perfect' and e.profile_id <> p_id and not forja_is_friend(p_id, e.profile_id)) then raise exception 'no autorizado'; end if;
  if exists (select 1 from reactions where event_id = p_event and profile_id = p_id and kind = p_kind) then
    delete from reactions where event_id = p_event and profile_id = p_id and kind = p_kind;
  else
    insert into reactions(event_id, profile_id, kind) values (p_event, p_id, p_kind);
  end if;
end $$;

create or replace function public.forja_nudge(p_id uuid, p_secret text, p_to uuid, p_kind text default 'animo') returns void
language plpgsql security definer set search_path = public as $$
begin
  if not forja_auth(p_id, p_secret) then raise exception 'no autorizado'; end if;
  if p_kind not in ('animo', 'duelo') then raise exception 'tipo invalido'; end if;
  if not (case when p_kind = 'animo' then forja_knows(p_id, p_to) else forja_is_friend(p_id, p_to) end) then raise exception 'no es tu amigo'; end if;
  if not exists (select 1 from nudges where from_id = p_id and to_id = p_to and kind = p_kind and day = forja_today()) then
    insert into nudges(from_id, to_id, kind) values (p_id, p_to, p_kind);
  end if;
end $$;

create or replace function public.forja_block(p_id uuid, p_secret text, p_other uuid, p_on boolean default true) returns void
language plpgsql security definer set search_path = public as $$
begin
  if not forja_auth(p_id, p_secret) then raise exception 'no autorizado'; end if;
  if p_other = p_id then raise exception 'es tu propio codigo'; end if;
  if not p_on then delete from blocks where who = p_id and other = p_other; return; end if;
  -- Solo se bloquea a un amigo o compañero de grupo: así nadie prueba identificadores al azar.
  if not forja_is_friend(p_id, p_other) and not forja_groupmate(p_id, p_other) then raise exception 'no es tu amigo'; end if;
  insert into blocks(who, other) values (p_id, p_other) on conflict do nothing;
  delete from friendships where (a = p_id and b = p_other) or (a = p_other and b = p_id);
  delete from nudges where (from_id = p_id and to_id = p_other) or (from_id = p_other and to_id = p_id);
  delete from duos where (host = p_id and guest = p_other) or (host = p_other and guest = p_id);
  delete from reactions r using events e where r.event_id = e.id
    and ((r.profile_id = p_id and e.profile_id = p_other) or (r.profile_id = p_other and e.profile_id = p_id));
end $$;

create or replace function public.forja_report(p_kind text, p_text text default '', p_extra text default '', p_contact text default '',
  p_id uuid default null, p_secret text default null, p_about uuid default null) returns void
language plpgsql security definer set search_path = public as $$
declare v_who uuid; v profiles; g groups; v_extra text := left(coalesce(p_extra, ''), 6000);
begin
  if p_id is not null then
    if not forja_auth(p_id, p_secret) then raise exception 'no autorizado'; end if;
    v_who := p_id;
  end if;
  perform pg_advisory_xact_lock(hashtext('forja_reports'));
  delete from reports where done and day < forja_today() - 180;
  if (select count(*) from reports where day = forja_today() and reporter is not distinct from v_who) >= (case when v_who is null then 100 else 20 end)
    then raise exception 'muchos reportes'; end if;
  if p_kind = 'perfil' then
    if v_who is null or p_about is null or not (forja_is_friend(v_who, p_about) or forja_groupmate(v_who, p_about)) then raise exception 'no es tu amigo'; end if;
    select * into v from profiles where id = p_about;
    v_extra := left('Nombre: ' || v.name || ' · Frase: ' || v.motto || ' · Foto: ' || case when v.photo = '' then 'no' else 'sí' end || ' · ' || v.code, 600);
  elsif p_kind = 'grupo' then
    if v_who is null or not exists (select 1 from group_members where group_id = p_about and profile_id = v_who) then raise exception 'no autorizado'; end if;
    select * into g from groups where id = p_about;
    v_extra := left('Grupo: ' || g.name || ' · ' || g.code || ' · ' || (select count(*) from group_members where group_id = g.id) || ' personas', 600);
  end if;
  if length(trim(coalesce(p_text, ''))) = 0 and v_extra = '' then raise exception 'reporte vacio'; end if;
  insert into reports(kind, reporter, about, about_group, body, contact, extra)
  values (p_kind, v_who, case when p_kind = 'perfil' then p_about end, case when p_kind = 'grupo' then p_about end, left(coalesce(p_text, ''), 1500), left(coalesce(p_contact, ''), 120), v_extra);
  -- Con tres personas distintas, la foto y la frase (o el nombre del grupo) se ocultan solas hasta que alguien lo revise.
  if p_kind = 'perfil' and (select count(distinct reporter) from reports where about = p_about and kind = 'perfil' and not done) >= 3 then
    update profiles set hidden = true where id = p_about;
  elsif p_kind = 'grupo' and (select count(distinct reporter) from reports where about_group = p_about and not done) >= 3 then
    update groups set hidden = true where id = p_about;
  end if;
end $$;

create or replace function public.forja_reports(p_id uuid, p_secret text) returns json
language plpgsql security definer set search_path = public as $$
begin
  if not forja_auth(p_id, p_secret) then raise exception 'no autorizado'; end if;
  if not exists (select 1 from profiles where id = p_id and admin) then return null; end if;
  return coalesce((select json_agg(row_to_json(x)) from (
    select r.id, r.kind, r.body, r.contact, r.extra, r.created_at, coalesce(r.about, r.about_group) as about, coalesce(a.name, g.name, '') as about_name, coalesce(a.photo, '') as about_photo, coalesce(a.hidden, g.hidden, false) as hidden
    from reports r left join profiles a on a.id = r.about left join groups g on g.id = r.about_group where not r.done order by r.created_at desc limit 60) x), '[]'::json);
end $$;

create or replace function public.forja_report_close(p_id uuid, p_secret text, p_report bigint, p_hide boolean default null) returns void
language plpgsql security definer set search_path = public as $$
declare v reports;
begin
  if not forja_auth(p_id, p_secret) or not exists (select 1 from profiles where id = p_id and admin) then raise exception 'no autorizado'; end if;
  update reports set done = true where id = p_report returning * into v;
  if p_hide is null then return; end if;
  if v.about is not null then
    update profiles set hidden = p_hide where id = v.about;
    update reports set done = true where about = v.about;
  elsif v.about_group is not null then
    update groups set hidden = p_hide where id = v.about_group;
    update reports set done = true where about_group = v.about_group;
  end if;
end $$;

-- Códigos de amigo nuevos con 6 caracteres en vez de 4: más difíciles de adivinar. Los antiguos siguen sirviendo.
create or replace function public.forja_register(p_name text, p_color text default '#FF6A2B') returns json
language plpgsql security definer set search_path = public, extensions as $$
declare v_secret text := encode(extensions.gen_random_bytes(18), 'hex'); v_code text; v_id uuid; v_abc text := '23456789ABCDEFGHJKMNPQRSTUVWXYZ'; v_raw bytea;
begin
  if length(trim(coalesce(p_name, ''))) = 0 then raise exception 'nombre requerido'; end if;
  loop
    v_raw := extensions.gen_random_bytes(6);
    v_code := 'FORJA-' || (select string_agg(substr(v_abc, get_byte(v_raw, i) % 31 + 1, 1), '') from generate_series(0, 5) i);
    exit when not exists (select 1 from profiles where code = v_code);
  end loop;
  insert into profiles(secret_hash, code, name, color)
  values (encode(extensions.digest(v_secret, 'sha256'), 'hex'), v_code, left(trim(p_name), 30), coalesce(p_color, '#FF6A2B'))
  returning id into v_id;
  return json_build_object('id', v_id, 'secret', v_secret, 'code', v_code);
end $$;

revoke execute on function public.forja_group_care(), public.forja_blocked_pair(uuid, uuid), public.forja_groupmate(uuid, uuid), public.forja_knows(uuid, uuid),
  public.forja_group_day(uuid, text, date), public.forja_group_state(uuid, date), public.forja_local_day(date),
  public.forja_group_create(uuid, text, text, text, text, date), public.forja_group_join(uuid, text, text, date),
  public.forja_group_edit(uuid, text, uuid, text, text, text, int), public.forja_group_leave(uuid, text, uuid, uuid),
  public.forja_days(uuid, text, int[], jsonb), public.forja_groups(uuid, text, date, boolean) from public, anon, authenticated;
grant execute on function public.forja_group_create(uuid, text, text, text, text, date), public.forja_group_join(uuid, text, text, date),
  public.forja_group_edit(uuid, text, uuid, text, text, text, int), public.forja_group_leave(uuid, text, uuid, uuid),
  public.forja_days(uuid, text, int[], jsonb), public.forja_groups(uuid, text, date, boolean) to anon;
