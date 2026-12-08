-- needed for the exclusion constraint below (equality on uuid inside a GiST index)
create extension if not exists btree_gist;

create table venues
(
    id         uuid primary key,
    name       varchar(120) not null,
    city       varchar(80)  not null,
    address    varchar(200),
    created_at timestamptz  not null
);

create index idx_venues_city on venues (lower(city));

create table halls
(
    id         uuid primary key,
    venue_id   uuid        not null references venues (id),
    name       varchar(80) not null,
    capacity   int         not null check (capacity > 0),
    created_at timestamptz not null,
    constraint halls_unique_name_per_venue unique (venue_id, name)
);

create table seats
(
    id          uuid primary key,
    hall_id     uuid        not null references halls (id),
    zone        varchar(32) not null,
    row_index   int         not null,
    row_label   varchar(8)  not null,
    seat_number int         not null check (seat_number > 0),
    constraint seats_unique_position unique (hall_id, row_label, seat_number)
);

create index idx_seats_hall on seats (hall_id, row_index, seat_number);

create table events
(
    id            uuid primary key,
    hall_id       uuid         not null references halls (id),
    title         varchar(200) not null,
    type          varchar(16)  not null check (type in ('CONCERT', 'MOVIE', 'THEATRE', 'SPORT')),
    starts_at     timestamptz  not null,
    ends_at       timestamptz  not null,
    sales_open_at timestamptz  not null,
    currency      varchar(3)   not null,
    status        varchar(16)  not null check (status in ('DRAFT', 'PUBLISHED', 'CANCELLED')),
    version       bigint       not null default 0,
    created_at    timestamptz  not null,
    published_at  timestamptz,
    cancelled_at  timestamptz,
    constraint events_valid_schedule check (ends_at > starts_at and sales_open_at < starts_at),
    -- Two live events can never occupy the same hall at overlapping times. The service checks first,
    -- but only this constraint is safe against two concurrent requests that both pass the check.
    constraint events_no_overlap exclude using gist (hall_id with =, tstzrange(starts_at, ends_at) with &&)
        where (status <> 'CANCELLED')
);

create index idx_events_listing on events (status, starts_at);

create table event_prices
(
    event_id uuid           not null references events (id),
    zone     varchar(32)    not null,
    amount   numeric(10, 2) not null check (amount > 0),
    primary key (event_id, zone)
);
