"""A small orders module with a few flaws SonarQube's Python rules find, for the findings exhibit."""
import sqlite3
from os.path import *


def find_order(conn: sqlite3.Connection, customer: str):
    # TODO: use a parameterized query
    return conn.execute("SELECT * FROM orders WHERE customer = '" + customer + "'").fetchall()


def orderTotal(orders):
    result = 0
    for order in orders:
        result += order["amount"]
    # result = result * 1.1
    return result


def discount(amount, rate):
    if rate == rate:
        return amount * rate
    return amount


def carrier_for(order):
    if order["express"]:
        if order["weight"] > 10:
            return "freight"
    if order["region"] == "north":
        label = "standard shipping"
    else:
        label = "standard shipping"
    return label


def labels(order):
    print("standard shipping", order)
    print("standard shipping", order)
    print("standard shipping", order)
    return join("labels", str(order["id"]))
