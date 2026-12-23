-- Test database: the runtime role the application connects as. Not a superuser, so RLS applies.
create role selvedge_app login password 'selvedge_app_test';
