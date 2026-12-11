package android.car;

import android.content.Context;
import android.content.ServiceConnection;

/** Stub of the Android 9 android.car.Car API surface the engine uses. */
public final class Car {
    public static final String PROPERTY_SERVICE = "property";

    public static Car createCar(Context context, ServiceConnection serviceConnectionListener) {
        throw new RuntimeException("Stub!");
    }

    public void connect() throws IllegalStateException {
        throw new RuntimeException("Stub!");
    }

    public void disconnect() {
        throw new RuntimeException("Stub!");
    }

    public boolean isConnected() {
        throw new RuntimeException("Stub!");
    }

    public Object getCarManager(String serviceName) {
        throw new RuntimeException("Stub!");
    }
}
