create table customer (id int primary key);
create table loan (
  reference text not null,
  amount    numeric not null,
  -- checked only at the commit, to test a failure there
  customer  int references customer deferrable initially deferred
);
