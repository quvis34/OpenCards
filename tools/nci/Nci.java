// SPDX-License-Identifier: AGPL-3.0-or-later
import android.os.HwBinder;
import android.os.HwParcel;
import android.os.IBinder;
import android.os.IHwBinder;
import android.os.Parcel;
import android.os.ServiceManager;

import java.util.ArrayList;

/**
 * Sends one raw NCI packet to the NFC controller.
 *
 * Android 13+ exposes the NFC HAL through AIDL, while Android 8-12 uses HIDL.
 * The write is the same operation in both cases. This helper uses only
 * framework classes so it can run through app_process as root without a native
 * HAL client.
 */
public final class Nci {
    private static final String AIDL_IFACE = "android.hardware.nfc.INfc";
    private static final String AIDL_SERVICE = AIDL_IFACE + "/default";
    private static final String HIDL_TOKEN = "android.hardware.nfc@1.0::INfc";

    private static final int AIDL_WRITE = 8;
    private static final int HIDL_WRITE = 2;

    interface Transport {
        String id();

        boolean write(byte[] packet) throws Throwable;
    }

    /**
     * Ordered list of supported HAL transports. To add a vendor or HAL version,
     * implement Transport and register it here; the first successful write wins.
     */
    private static final Transport[] TRANSPORTS = {
            new AidlTransport(),
            new HidlTransport("android.hardware.nfc@1.2::INfc"),
            new HidlTransport("android.hardware.nfc@1.1::INfc"),
            new HidlTransport("android.hardware.nfc@1.0::INfc")
    };

    private Nci() {
    }

    static byte[] hex(String value) {
        String text = value.replaceAll("[^0-9a-fA-F]", "");
        int length = text.length() / 2;
        byte[] bytes = new byte[length];
        for (int i = 0; i < length; i++) {
            bytes[i] = (byte) Integer.parseInt(
                    text.substring(i * 2, i * 2 + 2), 16);
        }
        return bytes;
    }

    private static void print(String line) {
        System.out.println(line);
    }

    private static boolean matches(String mode, Transport transport) {
        if ("aidl".equals(mode)) {
            return transport.id().startsWith("aidl");
        }
        if ("hidl".equals(mode)) {
            return transport.id().startsWith("hidl");
        }
        return true;
    }

    public static void main(String[] args) {
        String mode = "auto";
        String hexPacket = null;
        for (String arg : args) {
            if ("--aidl".equals(arg)) {
                mode = "aidl";
            } else if ("--hidl".equals(arg)) {
                mode = "hidl";
            } else if (!arg.startsWith("--")) {
                hexPacket = arg;
            }
        }
        if (hexPacket == null) {
            print("ERR no_packet");
            return;
        }

        byte[] packet;
        try {
            packet = hex(hexPacket);
        } catch (Throwable error) {
            print("ERR bad_packet");
            return;
        }
        if (packet.length < 3) {
            print("ERR bad_packet");
            return;
        }

        for (Transport transport : TRANSPORTS) {
            if (!matches(mode, transport)) continue;
            try {
                if (transport.write(packet)) {
                    print("ok=1 transport=" + transport.id());
                    return;
                }
            } catch (Throwable error) {
                print("transport=" + transport.id()
                        + " error=" + error.getClass().getSimpleName()
                        + ":" + String.valueOf(error.getMessage()).replace('\n', ' '));
            }
        }
        print("ERR no_working_hal");
    }

    private static final class AidlTransport implements Transport {
        @Override
        public String id() {
            return "aidl";
        }

        @Override
        public boolean write(byte[] packet) throws Throwable {
            IBinder binder = ServiceManager.getService(AIDL_SERVICE);
            if (binder == null) return false;

            Parcel data = Parcel.obtain();
            Parcel reply = Parcel.obtain();
            try {
                data.writeInterfaceToken(AIDL_IFACE);
                data.writeByteArray(packet);
                boolean transacted = binder.transact(AIDL_WRITE, data, reply, 0);
                reply.readException();
                int result = reply.dataAvail() >= 4 ? reply.readInt() : -1;
                print("transport=aidl transact=" + transacted + " result=" + result);
                return transacted && result > 0;
            } finally {
                reply.recycle();
                data.recycle();
            }
        }
    }

    private static final class HidlTransport implements Transport {
        private final String iface;

        HidlTransport(String iface) {
            this.iface = iface;
        }

        @Override
        public String id() {
            return "hidl:" + iface;
        }

        @Override
        public boolean write(byte[] packet) throws Throwable {
            IHwBinder binder = HwBinder.getService(iface, "default");
            if (binder == null) return false;

            HwParcel data = new HwParcel();
            HwParcel reply = new HwParcel();
            try {
                data.writeInterfaceToken(HIDL_TOKEN);
                ArrayList<Byte> bytes = new ArrayList<>(packet.length);
                for (byte value : packet) bytes.add(value);
                data.writeInt8Vector(bytes);
                binder.transact(HIDL_WRITE, data, reply, 0);
                reply.verifySuccess();
                int result = reply.readInt32();
                print("transport=" + iface + " result=" + result);
                return result > 0;
            } finally {
                reply.release();
                data.release();
            }
        }
    }
}
