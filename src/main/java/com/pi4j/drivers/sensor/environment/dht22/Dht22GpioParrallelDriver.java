package com.pi4j.drivers.sensor.environment.dht22;

import com.pi4j.drivers.sensor.Sensor;
import com.pi4j.drivers.sensor.SensorDescriptor;
import com.pi4j.io.gpio.digital.DigitalState;
import com.pi4j.io.gpio.parallel.ParallelPort;
import java.util.concurrent.TimeUnit;

/**
 * Used to read the DHT22 temperature and humidity values.
 * <p>
 *     This blindly pulls a connected GPIO high a prescribed length of time and then
 *     awaits pulses on the same GPIO sent from the DHT22 device.
 * </p>
 */
public class Dht22GpioParrallelDriver implements Sensor {

    ParallelPort port;

    @Override
    public SensorDescriptor getDescriptor() {
        return new SensorDescriptor.Builder("DHT22_VIA_PARALLEL_PORT")
                .addValue(SensorDescriptor.Kind.TEMPERATURE)
                .addValue(SensorDescriptor.Kind.HUMIDITY)
                .build();
    }

    @Override
    public void readMeasurement(double[] doubles) {
        doubles = read();
    }

    public Measurement readMeasurement() {
     Measurement rval = new Measurement(0.0F, 0.0F);
        for (int i = 0; i < 20; i++) {
            sleepTimeMilliS(2000);  // spec requires 2 sec pause between readings
            double[] measures = read();
            if (measures != null) {
                rval = new Measurement((float) measures[0], (float) measures[1]);
                break;
            }
        }
        if (rval == null) {
            System.out.println(("DHT22 read failed"));
        }
        return rval;
    }

    @Override
    public void close() {
        // nothing required, user application created the GPIO, they own it
    }

    /**
     *  Class CTOR
     * @param port ParallelPort connected to DHT22
     */
    public Dht22GpioParrallelDriver(ParallelPort port) {
        this.port = port;
    }

    /**
     * Pin direction set for output usage
     */
    private void setDirectionOutputPin() {
        port.setDirection(ParallelPort.Direction.OUTPUT);
    }

    /**
     * Using the assigned logicPin, write the requested level
     *
     * @param state
     */
    private void dataOut(DigitalState state) {
        port.write((state == DigitalState.HIGH) ? 1 : 0);
    }

    /**
     * Pin direction set for input usage
     */
    private void setDirectionInputPin() {
        port.setDirection(ParallelPort.Direction.INPUT);
    }

    /**
     * Using the assigned logicPin, read its current level
     */
    private DigitalState dataIn() {
        int stateHigh = port.read();
        return ((stateHigh == 1) ? DigitalState.HIGH : DigitalState.LOW);
    }

    private double[] read() {
        setDirectionOutputPin();
        dataOut(DigitalState.LOW);
        long now = System.nanoTime();
        while (System.nanoTime() - now < 2000000) ;
        dataOut(DigitalState.HIGH);

        now = System.nanoTime();

        setDirectionInputPin();
        DigitalState state = dataIn();
        long val = 0, lastHi = now;
        int read = 0;
        while (System.nanoTime() - now < 10000000) {
                DigitalState next = dataIn();
            if (state != next) {
                if (next == DigitalState.HIGH)
                    lastHi = System.nanoTime();
                else {
                    val = (val << 1);
                    read++;
                    if ((System.nanoTime() - lastHi) / 1000 > 48)
                        val++;//  long duration high, signifies a 1
                }
                state = next;
            }
        }
        double[] rval = null;

        double temperature = 0.0;
        double humidity = 0.0;
        // Should be 40 bits but the first few bits are often missed and often equal 0.
        // 38 bits are sufficient to see if the checksum validates we read all pertinent bits;
        if (read >= 38) {
            int hi = (int) ((val & 0xff00000000L) >> 32), hd = (int) ((val & 0xff000000L) >> 24),
                    ti = (int) ((val & 0xff0000) >> 16), td = (int) ((val & 0xff00) >> 8),
                    cs = (int) (val & 0xff);
            //checksum validation
            if (cs == ((hi + hd + ti + td) & 0xff)) {
                temperature = ((((ti & 0x7f) << 8) + td) / 10.) * ((ti & 0x80) != 0 ? -1 : 1); // check if sign bit set (neg) multi by -1
                humidity = ((hi << 8) + hd) / 10;
                rval = new double[]{temperature, humidity};
            }        }
        return rval;
    }

    protected void sleepTimeMilliS(int milliSec) {
        TimeUnit tu = TimeUnit.MILLISECONDS;
        try {
            tu.sleep(milliSec);
        } catch (InterruptedException e) {
            throw new RuntimeException(e);
        }
    }

    /**
     * Used ot return results to application, providing
     * a print method.
     */
    public static class Measurement {
        private final float temperature;
        private final float humidity;

        Measurement(float temperature, float humidity) {
            this.temperature = temperature;
            this.humidity = humidity;
        }

        public float getTemperature() {
            return temperature;
        }

        public float getHumidity() {
            return humidity;
        }

        @Override
        public String toString() {
            return "Temperature = " + temperature + " °C; Humidity = " + humidity;
        }
    }

}

