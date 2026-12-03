insert into product values
    (1, 'МФУ Office M200', 'MFP', 24000, 2),
    (2, 'Картридж T200', 'CARTRIDGE', 2500, 3),
    (3, 'Принтер Office P100', 'PRINTER', 15000, 5),
    (4, 'Картридж T100', 'CARTRIDGE', 1800, 7)
on conflict (id) do nothing;
insert into compatibility values (1, 2), (3, 4) on conflict do nothing;
