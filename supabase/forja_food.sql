-- Cuenta cuántas comidas analizó cada teléfono por día. No guarda fotos, textos ni resultados.
-- Lo usa supabase/functions/food. Aplicado como migración forja_food_usage.
create table if not exists public.food_usage (day date not null, who text not null, n int not null default 0, primary key (day, who));
alter table public.food_usage enable row level security;
revoke all on public.food_usage from public, anon, authenticated;

create or replace function public.forja_food_take(p_who text, p_max int, p_total int) returns int
language plpgsql security definer set search_path = public as $$
declare v_day date := forja_today(); v_n int; v_all int;
begin
  perform pg_advisory_xact_lock(hashtext('forja_food'));
  delete from food_usage where day < v_day - 7;
  select coalesce(sum(n), 0) into v_all from food_usage where day = v_day;
  if v_all >= p_total then return -2; end if;
  select coalesce(max(n), 0) into v_n from food_usage where day = v_day and who = p_who;
  if v_n >= p_max then return -1; end if;
  insert into food_usage(day, who, n) values (v_day, p_who, 1) on conflict (day, who) do update set n = food_usage.n + 1;
  return p_max - v_n - 1;
end $$;

create or replace function public.forja_food_give(p_who text) returns void
language sql security definer set search_path = public as $$
  update food_usage set n = greatest(n - 1, 0) where day = forja_today() and who = p_who;
$$;
revoke execute on function public.forja_food_take(text, int, int), public.forja_food_give(text) from public, anon, authenticated;
grant execute on function public.forja_food_take(text, int, int), public.forja_food_give(text) to service_role;
grant select, insert, update, delete on public.food_usage to service_role;
