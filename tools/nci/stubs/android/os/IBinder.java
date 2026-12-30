// SPDX-License-Identifier: AGPL-3.0-or-later
package android.os;
public interface IBinder {
    int FIRST_CALL_TRANSACTION = 0x00000001;
    boolean transact(int code, Parcel data, Parcel reply, int flags);
}
