-- Forja · Borrar la cuenta, bloquear, reportar y revisar reportes.
-- Lo piden las reglas de Google Play, y sirve igual para la versión de GitHub.
alter table public.profiles add column if not exists hidden boolean not null default false;  -- foto y frase ocultas mientras se revisa
alter table public.profiles add column if not exists admin boolean not null default false;   -- puede leer los reportes desde la app

create table if not exists public.blocks (
  who uuid not null references public.profiles(id) on delete cascade,
  other uuid not null references public.profiles(id) on delete cascade,
  created_at timestamptz not null default now(),
  primary key (who, other)
);
create index if not exists blocks_other_idx on public.blocks(other);

create table if not exists public.reports (
  id bigserial primary key,
  kind text not null check (kind in ('perfil', 'comida', 'problema', 'error', 'datos')),
  reporter uuid references public.profiles(id) on delete set null,
  about uuid references public.profiles(id) on delete set null,
  body text not null default '',
  contact text not null default '',      -- solo si la persona quiso dejar un correo
  extra text not null default '',        -- versión y modelo del teléfono, o cómo se veía el perfil reportado
  day date not null default ((now() at time zone 'America/Santiago')::date),
  done boolean not null default false,
  created_at timestamptz not null default now()
);
create index if not exists reports_day_idx on public.reports(day);
create index if not exists reports_reporter_idx on public.reports(reporter);
create index if not exists reports_about_idx on public.reports(about);

alter table public.blocks enable row level security;
alter table public.reports enable row level security;
revoke all on table public.blocks, public.reports from public, anon, authenticated;

-- Un perfil oculto se ve sin foto ni frase.
create or replace function public.forja_public(p profiles, p_with_photo boolean default true) returns json
language sql stable set search_path = public as $$
  select json_build_object(
    'id', p.id, 'code', p.code, 'name', case when p.hidden then 'Perfil en revisión' else p.name end,
    'motto', case when p.hidden then '' else p.motto end, 'color', p.color,
    'photo', case when p_with_photo and not p.hidden then p.photo else '' end,
    'sports', to_json(p.sports), 'likes', case when p.hidden then '{}'::jsonb else p.likes end,
    'streak', p.streak, 'best', p.best, 'food', p.food,
    'active_total', p.active_total, 'perfect_total', p.perfect_total, 'week', p.week,
    'trained_today', p.trained_today and p.stats_day = forja_today(),
    'perfect_today', p.perfect_today and p.stats_day = forja_today(),
    'station', case when p.stats_day = forja_today() and p.trained_today then p.station else '' end
  )
$$;

create or replace function public.forja_add_friend(p_id uuid, p_secret text, p_code text) returns json
language plpgsql security definer set search_path = public as $$
declare v profiles;
begin
  if not forja_auth(p_id, p_secret) then raise exception 'no autorizado'; end if;
  select * into v from profiles where code = upper(trim(p_code));
  -- Si esa persona te bloqueó, la respuesta es la misma que con un código que no existe.
  if v.id is null or exists (select 1 from blocks where who = v.id and other = p_id) then raise exception 'codigo no encontrado'; end if;
  if v.id = p_id then raise exception 'es tu propio codigo'; end if;
  if exists (select 1 from blocks where who = p_id and other = v.id) then raise exception 'persona bloqueada'; end if;
  insert into friendships(a, b) values (least(p_id, v.id), greatest(p_id, v.id)) on conflict do nothing;
  return forja_public(v, true);
end $$;

-- p_on = true bloquea (y deja de ser amigo); false desbloquea.
create or replace function public.forja_block(p_id uuid, p_secret text, p_other uuid, p_on boolean default true) returns void
language plpgsql security definer set search_path = public as $$
begin
  if not forja_auth(p_id, p_secret) then raise exception 'no autorizado'; end if;
  if p_other = p_id then raise exception 'es tu propio codigo'; end if;
  if not p_on then delete from blocks where who = p_id and other = p_other; return; end if;
  -- Solo se bloquea a quien ya tienes de amigo: así nadie prueba identificadores al azar.
  if not forja_is_friend(p_id, p_other) then raise exception 'no es tu amigo'; end if;
  insert into blocks(who, other) values (p_id, p_other) on conflict do nothing;
  delete from friendships where (a = p_id and b = p_other) or (a = p_other and b = p_id);
  delete from nudges where (from_id = p_id and to_id = p_other) or (from_id = p_other and to_id = p_id);
  delete from duos where (host = p_id and guest = p_other) or (host = p_other and guest = p_id);
  delete from reactions r using events e where r.event_id = e.id
    and ((r.profile_id = p_id and e.profile_id = p_other) or (r.profile_id = p_other and e.profile_id = p_id));
end $$;

create or replace function public.forja_blocked(p_id uuid, p_secret text) returns json
language plpgsql security definer set search_path = public as $$
begin
  if not forja_auth(p_id, p_secret) then raise exception 'no autorizado'; end if;
  return coalesce((select json_agg(json_build_object('id', p.id, 'name', p.name, 'color', p.color) order by b.created_at desc)
    from blocks b join profiles p on p.id = b.other where b.who = p_id), '[]'::json);
end $$;

-- Reportes. Sin cuenta también se puede escribir (página web, errores), con un tope por día.
create or replace function public.forja_report(p_kind text, p_text text default '', p_extra text default '', p_contact text default '',
  p_id uuid default null, p_secret text default null, p_about uuid default null) returns void
language plpgsql security definer set search_path = public as $$
declare v_who uuid; v profiles; v_extra text := left(coalesce(p_extra, ''), 6000);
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
    if v_who is null or p_about is null or not forja_is_friend(v_who, p_about) then raise exception 'no es tu amigo'; end if;
    select * into v from profiles where id = p_about;
    v_extra := left('Nombre: ' || v.name || ' · Frase: ' || v.motto || ' · Foto: ' || case when v.photo = '' then 'no' else 'sí' end || ' · ' || v.code, 600);
  end if;
  if length(trim(coalesce(p_text, ''))) = 0 and v_extra = '' then raise exception 'reporte vacio'; end if;
  insert into reports(kind, reporter, about, body, contact, extra)
  values (p_kind, v_who, case when p_kind = 'perfil' then p_about end, left(coalesce(p_text, ''), 1500), left(coalesce(p_contact, ''), 120), v_extra);
  -- Con tres personas distintas, la foto y la frase se ocultan solas hasta que alguien lo revise.
  if p_kind = 'perfil' and (select count(distinct reporter) from reports where about = p_about and kind = 'perfil' and not done) >= 3 then
    update profiles set hidden = true where id = p_about;
  end if;
end $$;

create or replace function public.forja_reports(p_id uuid, p_secret text) returns json
language plpgsql security definer set search_path = public as $$
begin
  if not forja_auth(p_id, p_secret) then raise exception 'no autorizado'; end if;
  if not exists (select 1 from profiles where id = p_id and admin) then return null; end if;
  return coalesce((select json_agg(row_to_json(x)) from (
    select r.id, r.kind, r.body, r.contact, r.extra, r.created_at, r.about, coalesce(a.name, '') as about_name, coalesce(a.photo, '') as about_photo, coalesce(a.hidden, false) as hidden
    from reports r left join profiles a on a.id = r.about where not r.done order by r.created_at desc limit 60) x), '[]'::json);
end $$;

-- Cierra un reporte. p_hide: true oculta el perfil reportado, false lo deja visible, null no lo toca.
create or replace function public.forja_report_close(p_id uuid, p_secret text, p_report bigint, p_hide boolean default null) returns void
language plpgsql security definer set search_path = public as $$
declare v_about uuid;
begin
  if not forja_auth(p_id, p_secret) or not exists (select 1 from profiles where id = p_id and admin) then raise exception 'no autorizado'; end if;
  update reports set done = true where id = p_report returning about into v_about;
  if v_about is not null and p_hide is not null then
    update profiles set hidden = p_hide where id = v_about;
    update reports set done = true where about = v_about;
  end if;
end $$;

-- Borra el perfil y, en cascada, amistades, actividad, reacciones, ánimos, bloqueos y entrenos juntos.
create or replace function public.forja_delete_account(p_id uuid, p_secret text) returns void
language plpgsql security definer set search_path = public as $$
begin
  if not forja_auth(p_id, p_secret) then raise exception 'no autorizado'; end if;
  delete from profiles where id = p_id;
end $$;

-- Borra el respaldo con Google y el usuario que lo guarda. Solo la propia persona, con su sesión iniciada.
create or replace function public.forja_backup_delete() returns void
language plpgsql security definer set search_path = '' as $$
begin
  if auth.uid() is null then raise exception 'no autorizado'; end if;
  delete from public.backups where user_id = auth.uid();
  delete from auth.users where id = auth.uid();
end $$;

revoke execute on function public.forja_block(uuid, text, uuid, boolean), public.forja_blocked(uuid, text),
  public.forja_report(text, text, text, text, uuid, text, uuid), public.forja_reports(uuid, text), public.forja_report_close(uuid, text, bigint, boolean),
  public.forja_delete_account(uuid, text), public.forja_backup_delete() from public, anon, authenticated;
grant execute on function public.forja_block(uuid, text, uuid, boolean), public.forja_blocked(uuid, text),
  public.forja_report(text, text, text, text, uuid, text, uuid), public.forja_reports(uuid, text), public.forja_report_close(uuid, text, bigint, boolean),
  public.forja_delete_account(uuid, text) to anon;
grant execute on function public.forja_backup_delete() to authenticated;
