-- v2: estación del gimnasio donde entrenó hoy (rack · court · cardio · mat)
alter table public.profiles add column if not exists station text not null default '';
-- (forja_public y forja_push_stats se reemplazaron para incluir station; ver migración forja_station en Supabase)
