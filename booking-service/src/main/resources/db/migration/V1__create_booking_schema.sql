-- One row per seat per event: the unit that is held and sold.
create table event_seat
(
    event_id    uuid           not null,
    seat_id     uuid           not null,
    row_label   varchar(8)     not null,
    seat_number int            not null,
    zone        varchar(32)    not null,
    price       numeric(10, 2) not null check (price > 0),
    currency    varchar(3)     not null,
    status      varchar(16)    not null check (status in ('AVAILABLE', 'HELD', 'SOLD')),
    hold_id     uuid,
    held_until  timestamptz,
    version     bigint         not null default 0,
    primary key (event_id, seat_id),
    -- the state and its references always agree, whatever code path wrote the row
    constraint event_seat_state check (
        (status = 'AVAILABLE' and hold_id is null and held_until is null) or
        (status = 'HELD' and hold_id is not null and held_until is not null) or
        (status = 'SOLD' and hold_id is not null and held_until is null))
);

create index idx_event_seat_hold on event_seat (hold_id) where hold_id is not null;

create table holds
(
    id           uuid primary key,
    event_id     uuid           not null,
    customer_id  varchar(64)    not null,
    status       varchar(16)    not null check (status in ('ACTIVE', 'CONFIRMED', 'RELEASED', 'EXPIRED')),
    total_amount numeric(12, 2) not null,
    currency     varchar(3)     not null,
    expires_at   timestamptz    not null,
    created_at   timestamptz    not null,
    closed_at    timestamptz,
    version      bigint         not null default 0
);

-- the expiry sweeper scans only active holds, oldest deadline first
create index idx_holds_active_expiry on holds (expires_at) where status = 'ACTIVE';
create index idx_holds_customer on holds (customer_id, created_at desc);

create table hold_seats
(
    hold_id uuid not null references holds (id),
    seat_id uuid not null,
    primary key (hold_id, seat_id)
);

create table tickets
(
    id          uuid primary key,
    hold_id     uuid           not null references holds (id),
    event_id    uuid           not null,
    seat_id     uuid           not null,
    customer_id varchar(64)    not null,
    price       numeric(10, 2) not null,
    currency    varchar(3)     not null,
    issued_at   timestamptz    not null,
    -- last line of defence: whatever happens above, one seat of one event is sold once
    constraint tickets_one_per_seat unique (event_id, seat_id)
);
