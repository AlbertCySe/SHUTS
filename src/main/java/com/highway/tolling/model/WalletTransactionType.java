package com.highway.tolling.model;

public enum WalletTransactionType {
    /** The balance a wallet had before movements were recorded */
    OPENING,
    RECHARGE,
    TOP_UP,
    BILL,
    /** Made-up money from the "seed wallets" test action */
    SAMPLE
}
