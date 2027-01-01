\set ON_ERROR_STOP 1
create or replace function pg_temp.ok(c boolean, t text) returns void language plpgsql as $$ begin if c is distinct from true then raise exception 'FALLA: %', t; end if; raise notice 'bien: %', t; end $$;
create or replace function pg_temp.fails(q text, like_ text, t text) returns void language plpgsql as $$ begin begin execute q; exception when others then if sqlerrm like like_ then raise notice 'bien: %', t; return; end if; raise exception 'FALLA %: %', t, sqlerrm; end; raise exception 'FALLA: no falló %', t; end $$;
create temp table u(n text primary key, id uuid, s text, c text);
do $$ declare r json; x text; begin foreach x in array array['ana','beto','cami','dani'] loop r := forja_register(x, '#112233'); insert into u values (x, (r->>'id')::uuid, r->>'secret', r->>'code'); end loop; end $$;
select forja_add_friend(id, s, (select c from u where n='beto')) from u where n='ana' \g /dev/null
select forja_group_create(id, s, 'G', '#112233', 'half') from u where n='ana' \g /dev/null
select forja_group_join(u.id, u.s, (select code from groups where owner=(select id from u where n='ana'))) from u where n='cami' \g /dev/null
create or replace function pg_temp.send(a text, b text, t text, d boolean) returns bigint language sql as $$ select forja_duo_invite(x.id, x.s, y.id, t, jsonb_build_object('done', d, 'main', '[]'::jsonb)) from u x, u y where x.n=a and y.n=b $$;
create or replace function pg_temp.got(a text) returns json language sql as $$ select forja_shared(id, s) from u where n=a $$;
select pg_temp.send('ana','beto','Piernas',true), pg_temp.send('ana','beto','Empuje',true), pg_temp.send('ana','beto','Empuje',true) \g /dev/null
select pg_temp.ok(json_array_length(pg_temp.got('beto'))=2 and (pg_temp.got('beto')->0->>'fresh')::bool, 'dos rutinas, sin repetir la misma');
select pg_temp.send('ana','beto','Juntos',false) \g /dev/null
select pg_temp.ok((select forja_duo_inbox(id,s)->>'title' from u where n='beto')='Juntos', 'la invitación de hoy va primero');
select pg_temp.ok(json_array_length(pg_temp.got('beto'))=2, 'invitar no borra lo compartido');
select pg_temp.send('ana','cami','Empuje',true) \g /dev/null
select pg_temp.ok(json_array_length(pg_temp.got('cami'))=1, 'llega a alguien del grupo');
select pg_temp.fails($q$select pg_temp.send('ana','cami','Juntos',false)$q$, 'no es tu amigo', 'entrenar juntos, solo amigos');
select pg_temp.fails($q$select pg_temp.send('ana','dani','Empuje',true)$q$, 'no es tu amigo', 'a un desconocido no llega');
select forja_shared_mark(id, s, (pg_temp.got('beto')->0->>'id')::bigint, true) from u where n='beto' \g /dev/null
select pg_temp.ok(not (pg_temp.got('beto')->0->>'fresh')::bool and json_array_length(pg_temp.got('beto'))=2, 'vista sigue en la lista');
select forja_shared_mark(id, s, (pg_temp.got('beto')->0->>'id')::bigint, false) from u where n='cami' \g /dev/null
select pg_temp.ok(json_array_length(pg_temp.got('beto'))=2, 'nadie toca lo de otra persona');
select forja_shared_mark(id, s, (pg_temp.got('beto')->0->>'id')::bigint, false) from u where n='beto' \g /dev/null
select pg_temp.ok(json_array_length(pg_temp.got('beto'))=1, 'quitada');
select forja_block(u.id, u.s, (select id from u where n='ana')) from u where n='beto' \g /dev/null
select pg_temp.ok(pg_temp.got('beto')::text='[]', 'bloqueo oculta lo compartido');
update profiles set stats_day = forja_today()-7 where id=(select id from u where n='ana'); update profiles set stats_day = forja_today()-6 where id=(select id from u where n='cami');
select pg_temp.ok((select (forja_me(id,s)->>'away')::bool from u where n='ana') and not (select (forja_me(id,s)->>'away')::bool from u where n='cami') and not (select (forja_me(id,s)->>'away')::bool from u where n='dani'), 'una semana sin abrir');
