create table if not exists product (
    id bigint primary key,
    name text not null,
    category text not null,
    price numeric(12,2) not null check (price >= 0),
    stock integer not null check (stock >= 0)
);

create table if not exists compatibility (
    device_id bigint references product,
    cartridge_id bigint references product,
    primary key (device_id, cartridge_id)
);

create table if not exists sale (
    id uuid primary key,
    customer_name text not null,
    phone text not null,
    created_at timestamptz not null default now(),
    status text not null default 'NEW'
);

create table if not exists sale_item (
    sale_id uuid references sale,
    product_id bigint references product,
    quantity integer not null check (quantity > 0),
    unit_price numeric(12,2) not null,
    primary key (sale_id, product_id)
);
