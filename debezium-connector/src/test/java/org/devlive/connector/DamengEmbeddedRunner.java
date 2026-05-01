package org.devlive.connector;

import org.devlive.connector.dameng.DamengConnector;
import io.debezium.engine.ChangeEvent;
import io.debezium.engine.DebeziumEngine;
import io.debezium.engine.format.Json;
import io.debezium.relational.history.FileDatabaseHistory;
import org.apache.kafka.connect.storage.FileOffsetBackingStore;

import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

public class DamengEmbeddedRunner
{
    public static void main(String[] args)
            throws Exception
    {
        String propsPath = null;
        long runMs = 60000L;

        for (String arg : args) {
            if (arg.startsWith("--props=")) {
                propsPath = arg.substring("--props=".length());
            }
            else if (arg.startsWith("--run-ms=")) {
                runMs = Long.parseLong(arg.substring("--run-ms=".length()));
            }
        }

        if (propsPath == null || propsPath.isEmpty()) {
            System.err.println("Missing required --props=<path>");
            System.exit(1);
        }

        Properties props = new Properties();
        try (InputStream in = new FileInputStream(propsPath)) {
            props.load(in);
        }

        props.setProperty("connector.class", DamengConnector.class.getName());
        props.setProperty("offset.storage", FileOffsetBackingStore.class.getName());
        props.setProperty("database.history", FileDatabaseHistory.class.getCanonicalName());

        AtomicLong schemaOrOther = new AtomicLong(0);
        AtomicLong inserts = new AtomicLong(0);
        AtomicLong updates = new AtomicLong(0);
        AtomicLong deletes = new AtomicLong(0);
        AtomicBoolean success = new AtomicBoolean(true);
        CountDownLatch done = new CountDownLatch(1);

        DebeziumEngine<ChangeEvent<String, String>> engine = DebeziumEngine.create(Json.class)
                .using(props)
                .notifying(record -> {
                    String value = record.value();
                    if (value != null) {
                        if (value.contains("\"op\":\"c\"")) {
                            inserts.incrementAndGet();
                            return;
                        }
                        if (value.contains("\"op\":\"u\"")) {
                            updates.incrementAndGet();
                            return;
                        }
                        if (value.contains("\"op\":\"d\"")) {
                            deletes.incrementAndGet();
                            return;
                        }
                    }
                    schemaOrOther.incrementAndGet();
                })
                .using((ok, msg, error) -> {
                    success.set(ok);
                    done.countDown();
                    if (!ok && error != null) {
                        error.printStackTrace(System.err);
                    }
                })
                .build();

        ExecutorService executor = Executors.newSingleThreadExecutor();
        executor.execute(engine);

        Thread.sleep(runMs);
        try {
            engine.close();
        }
        catch (IOException ignored) {
        }

        done.await(30, TimeUnit.SECONDS);
        executor.shutdownNow();

        long dml = inserts.get() + updates.get() + deletes.get();
        System.out.println("SUMMARY dml_events=" + dml);
        System.out.println("SUMMARY inserts=" + inserts.get());
        System.out.println("SUMMARY updates=" + updates.get());
        System.out.println("SUMMARY deletes=" + deletes.get());
        System.out.println("SUMMARY schema_or_other_events=" + schemaOrOther.get());
        System.out.println("SUMMARY success=" + success.get());

        if (!success.get()) {
            System.exit(2);
        }
    }
}
