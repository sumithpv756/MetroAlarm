package com.sumith.metroalarm;
import android.content.SharedPreferences;

class Stops {
    static final String[] NAMES = {"DIP (Dubai Investment Park)", "Jumeirah Golf Estates", "Al Furjan", "Discovery Gardens", "The Gardens", "Expo 2020", "Mall of the Emirates", "BurJuman", "Union", "My bus stop"};
    static final double[][] POS = {{25.00548,55.15566},{25.01784,55.16336},{25.03052,55.15202},{25.03520,55.14537},{25.04379,55.13477},{24.96298,55.14686},{25.12130,55.20040},{25.25472,55.30427},{25.26634,55.31451}};
    static final int BUS = 9;
    static double[] get(int i, SharedPreferences p) {
        if (i != BUS) return POS[i];
        if (!p.contains("lat")) return null;
        return new double[]{p.getFloat("lat", 0), p.getFloat("lon", 0)};
    }
}
