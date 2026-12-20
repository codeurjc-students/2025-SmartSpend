#!/usr/bin/env python3
"""Copia los datos de MySQL a PostgreSQL (el esquema lo crea Flyway con V1__baseline_postgres.sql).

Requisitos:  pip install pymysql "psycopg[binary]" cryptography

Origen (MySQL):  MYSQL_HOST, MYSQL_PORT, MYSQL_DB, MYSQL_USER, MYSQL_PASSWORD, [MYSQL_SSL=true|false]
Destino (Postgres): AIVEN_DB_HOST, AIVEN_DB_PORT, AIVEN_DB_NAME, AIVEN_DB_USERNAME, AIVEN_DB_PASSWORD, [AIVEN_DB_SSL_MODE]

ATENCIÓN: vacía las tablas del destino (incluidas las categorías y datos demo que crean Flyway/DataLoader)
antes de copiar, conservando los ids originales. Hay que pasar --yes para confirmar.
"""
import os
import ssl
import sys

import pymysql
import psycopg

# Orden respetando claves foráneas
TABLES = [
    ("users", "user_id"),
    ("bank_accounts", "id"),
    ("categories", "id"),
    ("transactions", "id"),
    ("debts", "id"),
    ("budgets", "id"),
]


def env(name, default=None):
    value = os.environ.get(name, default)
    if value is None:
        sys.exit(f"Falta la variable de entorno {name}")
    return value


def connect_mysql():
    kwargs = {}
    if env("MYSQL_SSL", "true").lower() == "true":
        ctx = ssl.create_default_context()
        ctx.check_hostname = False
        ctx.verify_mode = ssl.CERT_NONE
        kwargs["ssl"] = ctx
    return pymysql.connect(
        host=env("MYSQL_HOST"), port=int(env("MYSQL_PORT", "3306")), database=env("MYSQL_DB"),
        user=env("MYSQL_USER"), password=env("MYSQL_PASSWORD"), charset="utf8mb4", **kwargs)


def connect_postgres():
    return psycopg.connect(
        host=env("AIVEN_DB_HOST"), port=env("AIVEN_DB_PORT"), dbname=env("AIVEN_DB_NAME"),
        user=env("AIVEN_DB_USERNAME"), password=env("AIVEN_DB_PASSWORD"),
        sslmode=env("AIVEN_DB_SSL_MODE", "require"))


def pg_columns(pg, table):
    rows = pg.execute(
        "SELECT column_name, data_type FROM information_schema.columns "
        "WHERE table_schema = 'public' AND table_name = %s ORDER BY ordinal_position", (table,)).fetchall()
    return {name: dtype for name, dtype in rows}


def mysql_columns(my, table):
    with my.cursor() as cur:
        cur.execute(
            "SELECT column_name FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = %s",
            (table,))
        return {row[0] for row in cur.fetchall()}


def convert(value, pg_type):
    if value is None:
        return None
    if pg_type == "boolean":
        # pymysql devuelve los BIT(1) como bytes (b'\x00' / b'\x01')
        if isinstance(value, (bytes, bytearray)):
            return int.from_bytes(value, "big") != 0
        return bool(value)
    if pg_type == "bytea":
        return bytes(value)
    return value


def main():
    if "--yes" not in sys.argv:
        sys.exit("Esto vacía las tablas de PostgreSQL antes de copiar. Repite el comando con --yes para continuar.")

    my = connect_mysql()
    with connect_postgres() as pg:
        tables = ", ".join(t for t, _ in reversed(TABLES))
        pg.execute(f"TRUNCATE {tables} RESTART IDENTITY CASCADE")

        for table, pk in TABLES:
            pg_cols = pg_columns(pg, table)
            my_cols = mysql_columns(my, table)
            if not my_cols:
                sys.exit(f"La tabla {table} no existe en MySQL")
            cols = [c for c in pg_cols if c in my_cols]
            skipped = [c for c in pg_cols if c not in my_cols]
            if skipped:
                print(f"  aviso: columnas sin equivalente en MySQL (quedan con su valor por defecto): {skipped}")

            # parent_id es una FK a la propia tabla: se inserta a NULL y se rellena después
            insert_cols = [c for c in cols if not (table == "transactions" and c == "parent_id")]
            select = ", ".join(f"`{c}`" for c in cols)
            with my.cursor() as cur:
                cur.execute(f"SELECT {select} FROM `{table}`")
                rows = cur.fetchall()

            idx = {c: i for i, c in enumerate(cols)}
            data = [[convert(r[idx[c]], pg_cols[c]) for c in insert_cols] for r in rows]
            placeholders = ", ".join(["%s"] * len(insert_cols))
            col_sql = ", ".join(f'"{c}"' for c in insert_cols)
            with pg.cursor() as cur:
                if data:
                    cur.executemany(f'INSERT INTO "{table}" ({col_sql}) VALUES ({placeholders})', data)
                if table == "transactions" and "parent_id" in idx:
                    parents = [(r[idx["parent_id"]], r[idx["id"]]) for r in rows if r[idx["parent_id"]] is not None]
                    if parents:
                        cur.executemany('UPDATE transactions SET parent_id = %s WHERE id = %s', parents)
                cur.execute(
                    f"SELECT setval(pg_get_serial_sequence('{table}', '{pk}'), "
                    f"COALESCE((SELECT MAX({pk}) FROM {table}), 1), (SELECT MAX({pk}) FROM {table}) IS NOT NULL)")
            print(f"{table}: {len(rows)} filas copiadas")

        print("\nVerificación (MySQL -> PostgreSQL):")
        ok = True
        for table, _ in TABLES:
            with my.cursor() as cur:
                cur.execute(f"SELECT COUNT(*) FROM `{table}`")
                n_my = cur.fetchone()[0]
            n_pg = pg.execute(f'SELECT COUNT(*) FROM "{table}"').fetchone()[0]
            flag = "OK" if n_my == n_pg else "DIFERENTE"
            ok &= n_my == n_pg
            print(f"  {table}: {n_my} -> {n_pg} {flag}")
        if not ok:
            pg.rollback()
            sys.exit("Los recuentos no coinciden; se ha hecho rollback.")
    my.close()
    print("Migración de datos completada.")


if __name__ == "__main__":
    main()
