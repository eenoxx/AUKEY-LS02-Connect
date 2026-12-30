package com.nox.aukeyls02;

import java.util.Calendar;

/** Bytes documented for the Haylou LS02. Not yet confirmed on the AUKEY LS02. */
final class WatchProtocol {
    static byte[] pairRequest() { return new byte[]{0x20, 0x02, 1, 2, 3, 4}; }

    static byte[] setTime(Calendar t) {
        int y = t.get(Calendar.YEAR);
        return new byte[]{0x04, (byte) (y >> 8), (byte) y, (byte) (t.get(Calendar.MONTH) + 1),
                (byte) t.get(Calendar.DAY_OF_MONTH), (byte) t.get(Calendar.HOUR_OF_DAY),
                (byte) t.get(Calendar.MINUTE), (byte) t.get(Calendar.SECOND)};
    }
}
