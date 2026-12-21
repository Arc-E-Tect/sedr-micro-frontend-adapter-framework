-- The schema of Family Ties, for H2 and PostgreSQL alike.
-- Hibernate checks the entities against it at startup (spring.jpa.hibernate.ddl-auto=validate).

create table persons (
    id         uuid         not null,
    first_name varchar(255) not null,
    last_name  varchar(255) not null,
    constraint pk_persons primary key (id),
    constraint uk_persons_name unique (first_name, last_name)
);

create table relationships (
    id             uuid         not null,
    from_person_id uuid         not null,
    to_person_id   uuid         not null,
    type           varchar(255) not null,
    constraint pk_relationships primary key (id),
    constraint fk_relationships_from_person foreign key (from_person_id) references persons (id),
    constraint fk_relationships_to_person foreign key (to_person_id) references persons (id),
    constraint ck_relationships_type check (type in ('PARENT', 'GRANDPARENT', 'SIBLING', 'CHILD', 'SPOUSE',
                                                     'COUSIN', 'UNCLE', 'AUNT', 'NEPHEW', 'NIECE'))
);
