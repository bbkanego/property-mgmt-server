package com.propertymanagement.server.domain;

/**
 * Direction of money movement in a property's ledger (see LedgerEntry).
 *
 * MONEY_IN  — cash received (payments, fees collected).
 * MONEY_OUT — cash paid out (vendor expenses, owner disbursements).
 */
public enum LedgerDirection {
    MONEY_IN,
    MONEY_OUT
}
