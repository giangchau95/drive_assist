package android.car.hardware.property;

import android.car.hardware.CarPropertyValue;

/** Stub of the read/subscribe part of CarPropertyManager (Android 9). */
public class CarPropertyManager {
    public interface CarPropertyEventCallback {
        void onChangeEvent(CarPropertyValue value);

        void onErrorEvent(int propId, int zone);
    }

    public boolean registerCallback(CarPropertyEventCallback callback, int propertyId, float rate) {
        throw new RuntimeException("Stub!");
    }

    public void unregisterCallback(CarPropertyEventCallback callback) {
        throw new RuntimeException("Stub!");
    }

    public boolean getBooleanProperty(int prop, int area) {
        throw new RuntimeException("Stub!");
    }

    public float getFloatProperty(int prop, int area) {
        throw new RuntimeException("Stub!");
    }

    public int getIntProperty(int prop, int area) {
        throw new RuntimeException("Stub!");
    }
}
