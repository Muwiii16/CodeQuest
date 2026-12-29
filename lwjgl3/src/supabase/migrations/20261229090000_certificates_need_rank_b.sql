-- Performance-based certification: a lesson counts toward a period or subject certificate only with rank B or higher.
do $$
declare
  fn record;
  def text;
begin
  for fn in select oid from pg_proc where pronamespace = 'public'::regnamespace
             and proname in ('issue_period_certificate', 'issue_subject_certificate') loop
    def := pg_get_functiondef(fn.oid);
    if position('p.rank in' in def) = 0 then
      execute replace(def, 'p.status = ''completed''', 'p.status = ''completed'' and p.rank in (''S'', ''A'', ''B'')');
    end if;
  end loop;
end
$$;
