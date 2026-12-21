-- Forja · Amigos
-- Todo se accede por funciones (RPC) que validan el id y la clave secreta del dispositivo.
-- Las tablas tienen RLS activado y ninguna política: nadie puede leerlas directamente.

create extension if not exists pgcrypto with schema extensions;

create table if not exists public.profiles (
  id uuid primary key default gen_random_uuid(),
  secret_hash text not null,
  code text unique not null,
  name text not null,
  motto text not null default '',
  color text not null default '#FF6A2B',
  photo text not null default '',          -- JPEG 256 px en base64
  sports text[] not null default '{}',
  likes jsonb not null default '{}',
  streak int not null default 0,
  best int not null default 0,
  food int not null default 0,
  active_total int not null default 0,
  perfect_total int not null default 0,
  week jsonb not null default '[]',
  trained_today boolean not null default false,
  perfect_today boolean not null default false,
  stats_day date,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create table if not exists public.friendships (
  a uuid not null references public.profiles(id) on delete cascade,
  b uuid not null references public.profiles(id) on delete cascade,
  created_at timestamptz not null default now(),
  primary key (a, b)
);

create table if not exists public.events (
  id bigserial primary key,
  profile_id uuid not null references public.profiles(id) on delete cascade,
  kind text not null,
  text text not null,
  day date not null default ((now() at time zone 'America/Santiago')::date),
  created_at timestamptz not null default now()
);
create index if not exists events_profile_idx on public.events(profile_id, created_at desc);

create table if not exists public.reactions (
  event_id bigint not null references public.events(id) on delete cascade,
  profile_id uuid not null references public.profiles(id) on delete cascade,
  kind text not null,
  primary key (event_id, profile_id, kind)
);

create table if not exists public.nudges (
  id bigserial primary key,
  from_id uuid not null references public.profiles(id) on delete cascade,
  to_id uuid not null references public.profiles(id) on delete cascade,
  kind text not null default 'animo',
  day date not null default ((now() at time zone 'America/Santiago')::date),
  seen boolean not null default false,
  created_at timestamptz not null default now()
);

alter table public.profiles enable row level security;
alter table public.friendships enable row level security;
alter table public.events enable row level security;
alter table public.reactions enable row level security;
alter table public.nudges enable row level security;

-- ───────── Utilidades ─────────
create or replace function public.forja_today() returns date language sql stable set search_path = public as $$
  select (now() at time zone 'America/Santiago')::date $$;

create or replace function public.forja_auth(p_id uuid, p_secret text) returns boolean
language sql stable security definer set search_path = public, extensions as $$
  select exists (select 1 from profiles where id = p_id and secret_hash = encode(extensions.digest(p_secret, 'sha256'), 'hex'))
$$;

create or replace function public.forja_is_friend(p_a uuid, p_b uuid) returns boolean
language sql stable security definer set search_path = public as $$
  select exists (select 1 from friendships where (a = p_a and b = p_b) or (a = p_b and b = p_a))
$$;

create or replace function public.forja_public(p profiles, p_with_photo boolean default true) returns json
language sql stable set search_path = public as $$
  select json_build_object(
    'id', p.id, 'code', p.code, 'name', p.name, 'motto', p.motto, 'color', p.color,
    'photo', case when p_with_photo then p.photo else '' end,
    'sports', to_json(p.sports), 'likes', p.likes,
    'streak', p.streak, 'best', p.best, 'food', p.food,
    'active_total', p.active_total, 'perfect_total', p.perfect_total, 'week', p.week,
    'trained_today', p.trained_today and p.stats_day = forja_today(),
    'perfect_today', p.perfect_today and p.stats_day = forja_today()
  )
$$;

-- ───────── Cuenta ─────────
create or replace function public.forja_register(p_name text, p_color text default '#FF6A2B') returns json
language plpgsql security definer set search_path = public, extensions as $$
declare v_secret text := encode(extensions.gen_random_bytes(18), 'hex'); v_code text; v_id uuid;
begin
  if length(trim(coalesce(p_name, ''))) = 0 then raise exception 'nombre requerido'; end if;
  loop
    v_code := 'FORJA-' || upper(substr(encode(extensions.gen_random_bytes(4), 'hex'), 1, 4));
    exit when not exists (select 1 from profiles where code = v_code);
  end loop;
  insert into profiles(secret_hash, code, name, color)
  values (encode(extensions.digest(v_secret, 'sha256'), 'hex'), v_code, left(trim(p_name), 30), coalesce(p_color, '#FF6A2B'))
  returning id into v_id;
  return json_build_object('id', v_id, 'secret', v_secret, 'code', v_code);
end $$;

create or replace function public.forja_me(p_id uuid, p_secret text) returns json
language plpgsql security definer set search_path = public as $$
declare v profiles;
begin
  if not forja_auth(p_id, p_secret) then raise exception 'no autorizado'; end if;
  select * into v from profiles where id = p_id;
  return forja_public(v, true);
end $$;

create or replace function public.forja_update_profile(p_id uuid, p_secret text, p_profile json) returns void
language plpgsql security definer set search_path = public as $$
begin
  if not forja_auth(p_id, p_secret) then raise exception 'no autorizado'; end if;
  update profiles set
    name = left(coalesce(nullif(trim(p_profile->>'name'), ''), name), 30),
    motto = left(coalesce(p_profile->>'motto', motto), 80),
    color = coalesce(p_profile->>'color', color),
    photo = case when (p_profile::jsonb) ? 'photo' then left(p_profile->>'photo', 200000) else photo end,
    sports = case when (p_profile::jsonb) ? 'sports' then array(select json_array_elements_text(p_profile->'sports')) else sports end,
    likes = coalesce((p_profile->'likes')::jsonb, likes),
    updated_at = now()
  where id = p_id;
end $$;

create or replace function public.forja_push_stats(p_id uuid, p_secret text, p_stats json, p_event_kind text default null, p_event_text text default null) returns void
language plpgsql security definer set search_path = public as $$
begin
  if not forja_auth(p_id, p_secret) then raise exception 'no autorizado'; end if;
  update profiles set
    streak = coalesce((p_stats->>'streak')::int, streak),
    best = coalesce((p_stats->>'best')::int, best),
    food = coalesce((p_stats->>'food')::int, food),
    active_total = coalesce((p_stats->>'active_total')::int, active_total),
    perfect_total = coalesce((p_stats->>'perfect_total')::int, perfect_total),
    week = coalesce((p_stats->'week')::jsonb, week),
    trained_today = coalesce((p_stats->>'trained_today')::boolean, false),
    perfect_today = coalesce((p_stats->>'perfect_today')::boolean, false),
    stats_day = forja_today(),
    updated_at = now()
  where id = p_id;
  if p_event_kind is not null and not exists (
    select 1 from events where profile_id = p_id and kind = p_event_kind and day = forja_today()
  ) then
    insert into events(profile_id, kind, text) values (p_id, p_event_kind, left(coalesce(p_event_text, ''), 140));
  end if;
end $$;

-- ───────── Amigos ─────────
create or replace function public.forja_add_friend(p_id uuid, p_secret text, p_code text) returns json
language plpgsql security definer set search_path = public as $$
declare v profiles;
begin
  if not forja_auth(p_id, p_secret) then raise exception 'no autorizado'; end if;
  select * into v from profiles where code = upper(trim(p_code));
  if v.id is null then raise exception 'codigo no encontrado'; end if;
  if v.id = p_id then raise exception 'es tu propio codigo'; end if;
  insert into friendships(a, b) values (least(p_id, v.id), greatest(p_id, v.id)) on conflict do nothing;
  return forja_public(v, true);
end $$;

create or replace function public.forja_remove_friend(p_id uuid, p_secret text, p_friend uuid) returns void
language plpgsql security definer set search_path = public as $$
begin
  if not forja_auth(p_id, p_secret) then raise exception 'no autorizado'; end if;
  delete from friendships where (a = p_id and b = p_friend) or (a = p_friend and b = p_id);
end $$;

create or replace function public.forja_friends(p_id uuid, p_secret text) returns json
language plpgsql security definer set search_path = public as $$
begin
  if not forja_auth(p_id, p_secret) then raise exception 'no autorizado'; end if;
  return coalesce((
    select json_agg(forja_public(p, true) order by p.streak desc)
    from profiles p
    where p.id in (select b from friendships where a = p_id union select a from friendships where b = p_id)
  ), '[]'::json);
end $$;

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
      where e.profile_id = p_id or forja_is_friend(p_id, e.profile_id)
      order by e.created_at desc
      limit 40
    ) x
  ), '[]'::json);
end $$;

create or replace function public.forja_react(p_id uuid, p_secret text, p_event bigint, p_kind text) returns void
language plpgsql security definer set search_path = public as $$
declare v_author uuid;
begin
  if not forja_auth(p_id, p_secret) then raise exception 'no autorizado'; end if;
  if p_kind not in ('vamos', 'punos', 'fuego') then raise exception 'reaccion invalida'; end if;
  select profile_id into v_author from events where id = p_event;
  if v_author is null or (v_author <> p_id and not forja_is_friend(p_id, v_author)) then raise exception 'no autorizado'; end if;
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
  if not forja_is_friend(p_id, p_to) then raise exception 'no es tu amigo'; end if;
  if p_kind not in ('animo', 'duelo') then raise exception 'tipo invalido'; end if;
  if not exists (select 1 from nudges where from_id = p_id and to_id = p_to and kind = p_kind and day = forja_today()) then
    insert into nudges(from_id, to_id, kind) values (p_id, p_to, p_kind);
  end if;
end $$;

create or replace function public.forja_inbox(p_id uuid, p_secret text) returns json
language plpgsql security definer set search_path = public as $$
declare v json;
begin
  if not forja_auth(p_id, p_secret) then raise exception 'no autorizado'; end if;
  select coalesce(json_agg(json_build_object('id', n.id, 'from', p.name, 'from_id', p.id, 'kind', n.kind) order by n.created_at), '[]'::json)
    into v from nudges n join profiles p on p.id = n.from_id where n.to_id = p_id and not n.seen;
  update nudges set seen = true where to_id = p_id and not seen;
  return v;
end $$;

-- Duelos enviados y recibidos de esta semana (lunes a domingo)
create or replace function public.forja_duels(p_id uuid, p_secret text) returns json
language plpgsql security definer set search_path = public as $$
begin
  if not forja_auth(p_id, p_secret) then raise exception 'no autorizado'; end if;
  return coalesce((
    select json_agg(distinct case when n.from_id = p_id then n.to_id else n.from_id end)
    from nudges n
    where n.kind = 'duelo' and (n.from_id = p_id or n.to_id = p_id)
      and n.day >= date_trunc('week', forja_today())::date
  ), '[]'::json);
end $$;

-- Solo las funciones públicas son accesibles desde la app
revoke all on all tables in schema public from anon, authenticated;
revoke execute on all functions in schema public from public, anon, authenticated;
grant execute on function
  public.forja_register(text, text), public.forja_me(uuid, text), public.forja_update_profile(uuid, text, json),
  public.forja_push_stats(uuid, text, json, text, text), public.forja_add_friend(uuid, text, text),
  public.forja_remove_friend(uuid, text, uuid), public.forja_friends(uuid, text), public.forja_feed(uuid, text),
  public.forja_react(uuid, text, bigint, text), public.forja_nudge(uuid, text, uuid, text),
  public.forja_inbox(uuid, text), public.forja_duels(uuid, text)
to anon;
alter default privileges in schema public revoke execute on functions from public, anon, authenticated;
