-- Forja · Entrenar juntos
-- Un amigo invita a otro a hacer su rutina de hoy. Solo viajan los ejercicios (sin notas) y cuántas series
-- lleva cada uno: nunca kilos, repeticiones hechas, peso corporal ni salud.

create table if not exists public.duos (
  id bigserial primary key,
  host uuid not null references public.profiles(id) on delete cascade,
  guest uuid not null references public.profiles(id) on delete cascade,
  title text not null,
  plan jsonb not null,
  status text not null default 'invited' check (status in ('invited', 'active', 'declined', 'ended')),
  day date not null default ((now() at time zone 'America/Santiago')::date),
  host_state jsonb not null default '{}',
  guest_state jsonb not null default '{}',
  created_at timestamptz not null default now()
);
create index if not exists duos_guest_idx on public.duos(guest, day);
create index if not exists duos_host_idx on public.duos(host, day);
alter table public.duos enable row level security;
revoke all on table public.duos from anon, authenticated;

create or replace function public.forja_duo_invite(p_id uuid, p_secret text, p_friend uuid, p_title text, p_plan jsonb) returns bigint
language plpgsql security definer set search_path = public as $$
declare v_id bigint;
begin
  if not forja_auth(p_id, p_secret) then raise exception 'no autorizado'; end if;
  if not forja_is_friend(p_id, p_friend) then raise exception 'no es tu amigo'; end if;
  if p_plan is null or length(p_plan::text) > 12000 then raise exception 'rutina invalida'; end if;
  delete from duos where host = p_id and (day < forja_today() - 7 or guest = p_friend);
  insert into duos(host, guest, title, plan) values (p_id, p_friend, left(coalesce(p_title, 'Rutina'), 60), p_plan) returning id into v_id;
  return v_id;
end $$;

create or replace function public.forja_duo_inbox(p_id uuid, p_secret text) returns json
language plpgsql security definer set search_path = public as $$
begin
  if not forja_auth(p_id, p_secret) then raise exception 'no autorizado'; end if;
  return (
    select json_build_object('id', d.id, 'from', p.name, 'title', d.title, 'plan', d.plan)
    from duos d join profiles p on p.id = d.host
    where d.guest = p_id and d.status = 'invited' and forja_is_friend(p_id, d.host)
      -- Una rutina ya hecha y compartida espera hasta 7 días; una invitación a entrenar juntos, solo hoy.
      and (d.day = forja_today() or (d.day > forja_today() - 7 and d.plan->>'done' = 'true'))
    order by d.created_at desc limit 1
  );
end $$;

create or replace function public.forja_duo_answer(p_id uuid, p_secret text, p_duo bigint, p_accept boolean) returns void
language plpgsql security definer set search_path = public as $$
begin
  if not forja_auth(p_id, p_secret) then raise exception 'no autorizado'; end if;
  update duos set status = case when p_accept then 'active' else 'declined' end
  where id = p_duo and guest = p_id and status = 'invited';
  if not found then raise exception 'invitacion no disponible'; end if;
end $$;

-- Deja mi avance y devuelve el del otro. p_end = true cierra la sesión compartida.
create or replace function public.forja_duo_sync(p_id uuid, p_secret text, p_duo bigint, p_state jsonb default null, p_end boolean default false) returns json
language plpgsql security definer set search_path = public as $$
declare v duos;
begin
  if not forja_auth(p_id, p_secret) then raise exception 'no autorizado'; end if;
  select * into v from duos where id = p_duo and (host = p_id or guest = p_id);
  if v.id is null then return json_build_object('status', 'ended'); end if;
  if p_state is not null and length(p_state::text) <= 6000 then
    if v.host = p_id then update duos set host_state = p_state where id = p_duo; v.host_state := p_state;
    else update duos set guest_state = p_state where id = p_duo; v.guest_state := p_state; end if;
  end if;
  if p_end and v.status in ('invited', 'active') then update duos set status = 'ended' where id = p_duo; v.status := 'ended'; end if;
  return json_build_object('status', v.status, 'partner', case when v.host = p_id then v.guest_state else v.host_state end);
end $$;

revoke execute on function public.forja_duo_invite(uuid, text, uuid, text, jsonb), public.forja_duo_inbox(uuid, text),
  public.forja_duo_answer(uuid, text, bigint, boolean), public.forja_duo_sync(uuid, text, bigint, jsonb, boolean) from public, authenticated;
grant execute on function public.forja_duo_invite(uuid, text, uuid, text, jsonb), public.forja_duo_inbox(uuid, text),
  public.forja_duo_answer(uuid, text, bigint, boolean), public.forja_duo_sync(uuid, text, bigint, jsonb, boolean) to anon;
