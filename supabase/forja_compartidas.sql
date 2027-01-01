-- Forja · Rutinas compartidas: una lista de lo que te mandaron, también entre compañeros de grupo.

-- «away»: más de una semana sin abrir Forja. Sirve para no mandarle algo a un perfil antiguo.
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
    'station', case when p.stats_day = forja_today() and p.trained_today then p.station else '' end,
    'away', coalesce(p.stats_day, p.created_at::date) < forja_today() - 6
  )
$$;

-- Una rutina ya hecha queda 30 días en la lista de quien la recibe. Una invitación a entrenar juntos reemplaza a la anterior.
create or replace function public.forja_duo_invite(p_id uuid, p_secret text, p_friend uuid, p_title text, p_plan jsonb) returns bigint
language plpgsql security definer set search_path = public as $$
declare v_id bigint; v_done boolean := coalesce(p_plan->>'done', 'false') = 'true'; v_title text := left(coalesce(p_title, 'Rutina'), 60);
begin
  if not forja_auth(p_id, p_secret) then raise exception 'no autorizado'; end if;
  if not (case when v_done then forja_knows(p_id, p_friend) else forja_is_friend(p_id, p_friend) end) then raise exception 'no es tu amigo'; end if;
  if p_plan is null or length(p_plan::text) > 12000 then raise exception 'rutina invalida'; end if;
  delete from duos where host = p_id and (day < forja_today() - 30
    or (guest = p_friend and ((not v_done and coalesce(plan->>'done', 'false') <> 'true') or (v_done and plan->>'done' = 'true' and title = v_title and day = forja_today()))));
  delete from duos where id in (select id from duos where host = p_id and guest = p_friend order by id desc offset 19);
  insert into duos(host, guest, title, plan) values (p_id, p_friend, v_title, p_plan) returning id into v_id;
  return v_id;
end $$;

create or replace function public.forja_duo_inbox(p_id uuid, p_secret text) returns json
language plpgsql security definer set search_path = public as $$
begin
  if not forja_auth(p_id, p_secret) then raise exception 'no autorizado'; end if;
  return (
    select json_build_object('id', d.id, 'from', p.name, 'title', d.title, 'plan', d.plan)
    from duos d join profiles p on p.id = d.host
    where d.guest = p_id and d.status = 'invited' and forja_knows(p_id, d.host)
      -- Una rutina ya hecha y compartida espera hasta 7 días; una invitación a entrenar juntos, solo hoy.
      and (d.day = forja_today() or (d.day > forja_today() - 7 and d.plan->>'done' = 'true'))
    order by coalesce(d.plan->>'done', 'false') = 'true', d.created_at desc limit 1
  );
end $$;

-- Lo que te compartieron en los últimos 30 días. «fresh»: todavía no lo abres.
create or replace function public.forja_shared(p_id uuid, p_secret text) returns json
language plpgsql security definer set search_path = public as $$
begin
  if not forja_auth(p_id, p_secret) then raise exception 'no autorizado'; end if;
  return coalesce((select json_agg(row_to_json(x)) from (
    select d.id, case when p.hidden then 'Perfil en revisión' else p.name end as "from", p.color, d.title, d.day, d.plan, d.status = 'invited' as fresh
    from duos d join profiles p on p.id = d.host
    where d.guest = p_id and d.status <> 'declined' and d.plan->>'done' = 'true' and d.day > forja_today() - 30 and forja_knows(p_id, d.host)
    order by d.created_at desc limit 30) x), '[]'::json);
end $$;

-- Abrirla la marca como vista; quitarla la saca de tu lista.
create or replace function public.forja_shared_mark(p_id uuid, p_secret text, p_shared bigint, p_keep boolean) returns void
language plpgsql security definer set search_path = public as $$
begin
  if not forja_auth(p_id, p_secret) then raise exception 'no autorizado'; end if;
  update duos set status = case when p_keep then 'active' else 'declined' end where id = p_shared and guest = p_id and plan->>'done' = 'true';
end $$;

revoke execute on function public.forja_shared(uuid, text), public.forja_shared_mark(uuid, text, bigint, boolean) from public, anon, authenticated;
grant execute on function public.forja_shared(uuid, text), public.forja_shared_mark(uuid, text, bigint, boolean) to anon;
