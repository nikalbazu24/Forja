\set ON_ERROR_STOP 1
set client_min_messages = notice;
create or replace function pg_temp.ok(c boolean, t text) returns void language plpgsql as $$ begin if c is distinct from true then raise exception 'FALLA: %', t; end if; raise notice 'bien: %', t; end $$;
create or replace function pg_temp.fails(q text, like_ text, t text) returns void language plpgsql as $$ begin begin execute q; exception when others then if sqlerrm like like_ then raise notice 'bien: %', t; return; end if; raise exception 'FALLA %: %', t, sqlerrm; end; raise exception 'FALLA: no falló %', t; end $$;
create temp table u(n text primary key, id uuid, s text);
do $$ declare r json; x text; begin foreach x in array array['ana','beto','cami','dani','eva','fer'] loop r := forja_register(x, '#112233'); insert into u values (x, (r->>'id')::uuid, r->>'secret'); end loop; end $$;
grant select on u to anon; 
select pg_temp.ok((select code from profiles limit 1) ~ '^FORJA-[2-9A-Z]{6}$', 'codigo de 6');
-- crear y unirse
create temp table g as select forja_group_create(id, s, '  Los de Siempre  ', '#1b669f', 'half') id from u where n='ana';
select pg_temp.ok((select code ~ '^GRUPO-[2-9A-Z]{6}$' and name='Los de Siempre' from groups), 'grupo creado');
select forja_group_join(u.id, u.s, lower((select code from groups))) from u where n in ('beto','cami','dani','eva');
select pg_temp.fails(format('select forja_group_join(%L,%L,%L)', id, s, 'GRUPO-XXXXXX'), 'grupo no encontrado', 'codigo malo') from u where n='fer';
select pg_temp.fails(format('select forja_groups(%L,%L)', id, 'otra'), 'no autorizado', 'clave mala') from u where n='ana';
select pg_temp.ok(forja_groups(id, s)::text='[]', 'fer no ve nada') from u where n='fer';
select pg_temp.fails(format('select forja_nudge(%L,%L,%L)', u.id, u.s, (select id from u where n='ana')), 'no es tu amigo', 'fer no anima') from u where n='fer';
-- días
select forja_days(id, s, '{1,2,3,4,5,6,7}', jsonb_build_object(forja_today(), 'y')) from u where n='ana';
select forja_days(id, s, '{1,2,3,4,5,6,7}', jsonb_build_object(forja_today(), 'm', '2020-01-01', 'y')) from u where n<>'ana';
select pg_temp.ok((select count(*) from member_days)=5, 'solo miembros y fechas cercanas');
create or replace function pg_temp.gr(x text) returns json language sql as $$ select forja_groups(id, s, forja_today(), false)->0 from u where n=x $$;
select pg_temp.ok((j->>'status')='missed' and (j->>'need')='3' and (j->>'trained')='1' and (j->>'streak')='0', 'faltan: '||(j->>'need')) from (select pg_temp.gr('ana') j) t;
select forja_days(id, s, '{1,2,3,4,5,6,7}', jsonb_build_object(forja_today(), 'y')) from u where n in ('beto','cami');
select pg_temp.ok((j->>'status')='done' and (j->>'streak')='1' and json_array_length(j->'members')=5 and (j->>'goal')::int=28 and (j->>'week_total')::int=3, 'tres de cinco') from (select pg_temp.gr('ana') j) t;
-- historia: el grupo nació hace 20 días
update group_members set since = forja_today()-20, joined_at = now()-interval '20 days'; update groups set settled = forja_today()-21, streak=0, best=0; delete from group_days;
delete from member_days;
insert into member_days select u.id, d::date, case when n in ('ana','beto','cami') then 'y' else 'm' end from u, generate_series(forja_today()-20, forja_today(), '1 day') d where n<>'fer';
select pg_temp.ok((j->>'streak')='21' and (j->>'best')='21', '21 dias seguidos: '||(j->>'streak')) from (select pg_temp.gr('ana') j) t;
select pg_temp.ok((select count(*) from group_days)=19 and (select settled from groups)=forja_today()-2, 'cerrados hasta anteayer');
-- dani y eva no entrenan hace 20 días: en pausa, así que bastan 2 de 3
select pg_temp.ok((j->>'need')='2' and (select count(*) from json_array_elements(j->'members') m where (m->>'paused')::bool)=2, 'pausa') from (select pg_temp.gr('ana') j) t;
-- ayer falla: comodín provisional
update member_days set state='m' where day=forja_today()-1;
select pg_temp.ok((j->>'streak')='20' , 'ayer con comodin: '||(j->>'streak')) from (select pg_temp.gr('ana') j) t;
select pg_temp.ok((select count(*) from group_days where status='saved')=0, 'ayer no queda cerrado');
-- llega tarde lo de ayer
update member_days set state='y' where day=forja_today()-1 and profile_id in (select id from u where n in ('ana','beto'));
select pg_temp.ok((pg_temp.gr('ana')->>'streak')='21', 'sincronizó tarde y se recupera');
-- dos fallas la misma semana cortan; en semanas distintas se salvan
update groups set settled=forja_today()-21, streak=0, best=0; delete from group_days;
update member_days set state='m' where day in (date_trunc('week',forja_today())::date-7, date_trunc('week',forja_today())::date-6);
select pg_temp.ok((j->>'streak')::int = forja_today()-(date_trunc('week',forja_today())::date-6) and (j->>'best')::int>0, 'dos fallas cortan: '||(j->>'streak')) from (select pg_temp.gr('ana') j) t;
select pg_temp.ok((select count(*) from group_days where status='saved')=1 and (select count(*) from group_days where status='missed')=1, 'un comodin por semana');
-- cambiar un día ya cerrado no toca la racha
update member_days set state='m' where day=forja_today()-5;
select pg_temp.ok((pg_temp.gr('ana')->>'streak')::int = forja_today()-(date_trunc('week',forja_today())::date-6), 'dia cerrado no cambia');
-- descanso de todos: neutral
update groups set settled=forja_today()-21, streak=0, best=0; delete from group_days; update member_days set state='y' where state='m' and profile_id in (select id from u where n in ('ana','beto','cami'));
update member_days set state='r' where day=forja_today()-3;
select pg_temp.ok((j->>'streak')='20', 'descanso neutro: '||(j->>'streak')) from (select pg_temp.gr('ana') j) t;
select pg_temp.ok((select status from group_days where day=forja_today()-3)='rest', 'dia de descanso');
-- reglas
update groups set rule='all'; update member_days set state='m' where day=forja_today() and profile_id=(select id from u where n='cami');
select pg_temp.ok((j->>'status')='missed' and (j->>'need')='3', 'todos') from (select pg_temp.gr('ana') j) t;
update groups set rule='one'; update member_days set state='m' where day=forja_today() and profile_id=(select id from u where n='beto');
select pg_temp.ok((j->>'status')='done' and (j->>'need')='1', 'uno') from (select pg_temp.gr('ana') j) t;
-- semana y privacidad
select pg_temp.ok(length(m->>'week')=7 and m->>'photo'='' and (m->'food') is null and (m->'motto') is null, 'semana '||(m->>'week')) from json_array_elements(pg_temp.gr('beto')->'members') m limit 1;
select forja_push_stats(id, s, '{"streak":5,"trained_today":true}', 'train', 'completó Empuje · 40 min.') from u where n='beto';
select forja_push_stats(id, s, '{"streak":5,"trained_today":true}', 'perfect', 'comió sano') from u where n='beto';
select pg_temp.ok((select bool_or(f->>'kind'='train') and not bool_or(f->>'kind'='perfect') from json_array_elements(pg_temp.gr('ana')->'feed') f), 'actividad sin comida');
select pg_temp.ok(forja_feed(id, s)::text !~ 'creó el grupo', 'lo del grupo no sale a amigos') from u where n='ana';
select forja_react(u.id, u.s, (select max(id) from events where kind='train'), 'fuego') from u where n='ana';
select pg_temp.fails(format('select forja_react(%L,%L,%s,%L)', id, s, (select max(e.id) from events e where kind='perfect'), 'fuego'), 'no autorizado', 'no reacciona a comida ajena') from u where n='ana';
select pg_temp.fails(format('select forja_react(%L,%L,%s,%L)', id, s, (select max(e.id) from events e where kind='train'), 'fuego'), 'no autorizado', 'fer no reacciona') from u where n='fer';
select forja_nudge(u.id, u.s, (select id from u where n='beto')) from u where n='ana';
select pg_temp.fails(format('select forja_nudge(%L,%L,%L,%L)', u.id, u.s, (select id from u where n='beto'), 'duelo'), 'no es tu amigo', 'duelo solo amigos') from u where n='ana';
-- bloqueo
select forja_block(u.id, u.s, (select id from u where n='beto')) from u where n='ana';
select pg_temp.ok((select count(*) from json_array_elements(pg_temp.gr('ana')->'members') m where m->>'name'='Alguien del grupo')=1 and pg_temp.gr('ana')->>'feed' !~ 'Empuje', 'bloqueo oculta') ;
select pg_temp.ok((select count(*) from json_array_elements(pg_temp.gr('beto')->'members') m where m->>'name'='Alguien del grupo')=1, 'bloqueo es mutuo');
select pg_temp.fails(format('select forja_nudge(%L,%L,%L)', u.id, u.s, (select id from u where n='ana')), 'no es tu amigo', 'bloqueado no anima') from u where n='beto';
select forja_block(u.id, u.s, (select id from u where n='beto'), false) from u where n='ana';
-- editar
select pg_temp.fails(format('select forja_group_edit(%L,%L,%L,%L)', u.id, u.s, (select id from g), 'X'), 'no estas a cargo', 'beto no edita') from u where n='beto';
select forja_group_edit(u.id, u.s, (select id from g), 'Nuevo', null, 'half', 12) from u where n='ana';
select pg_temp.ok((j->>'name')='Nuevo' and (j->>'goal')='12' and not (j->>'goal_auto')::bool, 'editado') from (select pg_temp.gr('ana') j) t;
-- reportar el grupo
select forja_report('grupo','nombre feo','','',u.id,u.s,(select id from g)) from u where n in ('beto','cami','dani');
select pg_temp.ok((pg_temp.gr('ana')->>'name')='Grupo en revisión', 'tres reportes ocultan el nombre');
update profiles set admin=true where id=(select id from u where n='fer');
select pg_temp.ok(json_array_length(forja_reports(id,s))=3, 'fer revisa') from u where n='fer';
select forja_report_close(u.id,u.s,(select max(id) from reports),false) from u where n='fer';
select pg_temp.ok((pg_temp.gr('ana')->>'name')='Nuevo' and (select bool_and(done) from reports), 'revisado');
select pg_temp.fails(format('select forja_report(%L,%L,%L,%L,%L,%L,%L)','grupo','a','','',u.id,u.s,(select id from g)),'no autorizado','fer no reporta un grupo ajeno') from u where n='fer';
-- sacar a alguien cambia el código
create temp table c as select code from groups;
select pg_temp.fails(format('select forja_group_leave(%L,%L,%L,%L)', u.id, u.s, (select id from g), (select id from u where n='ana')), 'no estas a cargo', 'beto no saca a nadie') from u where n='beto';
select forja_group_leave(u.id,u.s,(select id from g),(select id from u where n='eva')) from u where n='ana';
select pg_temp.ok((select code from groups)<>(select code from c) and not exists(select 1 from member_days where profile_id=(select id from u where n='eva')), 'código nuevo y días borrados');
-- se va la dueña: queda el más antiguo. Borrar cuentas vacía el grupo
update group_members set joined_at=now()-interval '25 days' where profile_id=(select id from u where n='beto');
select forja_delete_account(id,s) from u where n='ana';
select pg_temp.ok((select owner from groups)=(select id from u where n='beto'), 'queda beto a cargo');
select forja_group_leave(id,s,(select id from g)) from u where n in ('beto','cami');
select forja_delete_account(id,s) from u where n='dani';
select pg_temp.ok(not exists(select 1 from groups) and not exists(select 1 from member_days) and not exists(select 1 from group_days), 'grupo vacío se borra');
-- límites
do $$ declare i int; x u; begin select * into x from u where n='fer'; for i in 1..5 loop perform forja_group_create(x.id,x.s,'G'||i,'#000000','one'); end loop; end $$;
select pg_temp.fails(format('select forja_group_create(%L,%L,%L,%L,%L)',id,s,'G6','#000000','one'),'muchos grupos','tope de 5') from u where n='fer';
-- tablas cerradas
set role anon;
select pg_temp.fails('select * from groups','permission denied%','tabla cerrada');
select pg_temp.fails('select forja_group_state(gen_random_uuid(), current_date)','permission denied%','función interna cerrada');
