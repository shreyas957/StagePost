create table loan (reference text not null, amount numeric not null, risk_score int);
create table beneficiary (id text primary key, name text not null, iban text not null, version int not null);
