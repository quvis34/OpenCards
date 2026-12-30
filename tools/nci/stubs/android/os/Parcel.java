// SPDX-License-Identifier: AGPL-3.0-or-later
package android.os;
public class Parcel {
    public static Parcel obtain() { return null; }
    public void writeInterfaceToken(String name) {}
    public void writeByteArray(byte[] b) {}
    public void readException() {}
    public int readInt() { return 0; }
    public int dataAvail() { return 0; }
    public void recycle() {}
}
