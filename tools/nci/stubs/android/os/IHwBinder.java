// SPDX-License-Identifier: AGPL-3.0-or-later
package android.os;

public interface IHwBinder {
    boolean transact(int code, HwParcel request, HwParcel reply, int flags) throws RemoteException;
}
