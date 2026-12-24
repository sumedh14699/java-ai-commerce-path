package dev.commercepath.kafka.basics;

import java.nio.charset.StandardCharsets;
import org.apache.kafka.common.utils.Utils;

// region formula
/** The producer's rule for a record with a key and no explicit partition: a hash of the key, modulo the count. */
final class KeyPartitions {

    private KeyPartitions() {}

    static int partitionFor(String key, int partitions) {
        return Utils.toPositive(Utils.murmur2(key.getBytes(StandardCharsets.UTF_8))) % partitions;
    }
}
// endregion formula
