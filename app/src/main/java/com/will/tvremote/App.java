package com.will.tvremote;

import android.app.Application;

import com.will.tvremote.data.DeviceStore;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class App extends Application {
    public DeviceStore store;
    public ExecutorService io;

    @Override
    public void onCreate() {
        super.onCreate();
        store = new DeviceStore(this);
        io = Executors.newCachedThreadPool();
    }
}
