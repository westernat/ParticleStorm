package org.mesdag.particlestorm.data;

import com.mojang.datafixers.util.Either;
import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.*;

import java.util.*;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Stream;

public class DFUCompat {
    /// Replacement for Codec.dispatchedMap in DFU 6.0.8
    public static <K, V> Codec<Map<K, V>> dispatchedMap(Codec<K> keyCodec, Function<K, Codec<V>> dispatch) {
        return new Codec<>() {
            @Override
            public <T> DataResult<T> encode(Map<K, V> input, DynamicOps<T> ops, T prefix) {
                RecordBuilder<T> builder = ops.mapBuilder();
                for (Map.Entry<K, V> entry : input.entrySet()) {
                    DataResult<T> encodedKey = keyCodec.encodeStart(ops, entry.getKey());
                    if (encodedKey.result().isPresent()) {
                        Codec<V> valueCodec = dispatch.apply(entry.getKey());
                        DataResult<T> encodedValue = valueCodec.encodeStart(ops, entry.getValue());
                        if (encodedValue.result().isPresent()) {
                            builder.add(encodedKey.result().get(), encodedValue.result().get());
                        }
                    }
                }
                return builder.build(prefix);
            }

            @Override
            public <T> DataResult<Pair<Map<K, V>, T>> decode(DynamicOps<T> ops, T input) {
                return ops.getMap(input).flatMap(mapLike -> {
                    Map<K, V> result = new LinkedHashMap<>();
                    mapLike.entries().forEach(entry -> {
                        DataResult<K> keyResult = keyCodec.parse(ops, entry.getFirst());
                        if (keyResult.result().isPresent()) {
                            K key = keyResult.result().get();
                            Codec<V> valueCodec = dispatch.apply(key);
                            DataResult<V> valueResult = valueCodec.parse(ops, entry.getSecond());
                            if (valueResult.result().isPresent()) {
                                result.put(key, valueResult.result().get());
                            }
                        }
                    });
                    return DataResult.success(Pair.of(result, input));
                });
            }
        };
    }

    public static <T> MapCodec<T> fieldOf(Codec<T> codec, String defaultName, String... alias) {
        String[] names = new String[alias.length + 1];
        names[0] = defaultName;
        System.arraycopy(alias, 0, names, 1, alias.length);
        return new AliasFieldCodec<>(codec, names);
    }

    public static <T> MapCodec<Optional<T>> optionalFieldOf(Codec<T> codec, String... names) {
        return new AliasOptionalFieldCodec<>(codec, names);
    }

    public static <A> MapCodec<A> lenientOptionalFieldOf(Codec<A> codec, String name, Supplier<? extends A> value) {
        // 字段存在但解析失败时也退回默认值：1.21 的 lenientOptionalFieldOf 语义。
        Codec<A> lenient = Codec.either(codec, Codec.unit(value.get())).xmap(
                either -> either.map(Function.identity(), Function.identity()),
                Either::left
        );
        return Codec.optionalField(name, lenient).xmap(
                o -> o.orElseGet(value),
                a -> Objects.equals(a, value.get()) ? Optional.empty() : Optional.of(a)
        );
    }

    public static class AliasFieldCodec<A> extends MapCodec<A> {
        private final Codec<A> elementCodec;
        private final String[] names;

        public AliasFieldCodec(Codec<A> elementCodec, String[] names) {
            this.elementCodec = elementCodec;
            this.names = Arrays.stream(names).distinct().sorted().toArray(String[]::new);
        }

        @Override
        public <T> DataResult<A> decode(DynamicOps<T> ops, MapLike<T> input) {
            for (String name : names) {
                T t = input.get(name);
                if (t != null) {
                    return elementCodec.parse(ops, t);
                }
            }
            return DataResult.error(() -> "No field found among: " + Arrays.toString(names));
        }

        @Override
        public <T> RecordBuilder<T> encode(A input, DynamicOps<T> ops, RecordBuilder<T> prefix) {
            return prefix.add(names[0], elementCodec.encodeStart(ops, input));
        }

        @Override
        public <T> Stream<T> keys(DynamicOps<T> ops) {
            return Arrays.stream(names).map(ops::createString);
        }

        @Override
        public boolean equals(Object o) {
            return o == this || (
                    o instanceof AliasFieldCodec<?> that &&
                            Arrays.equals(names, that.names) &&
                            elementCodec.equals(that.elementCodec)
            );
        }

        @Override
        public int hashCode() {
            int result = Objects.hashCode(names);
            result = 31 * result + Objects.hashCode(elementCodec);
            return result;
        }

        @Override
        public String toString() {
            return "AliasFieldCodec{" +
                    "names='" + Arrays.toString(names) + '\'' +
                    ", elementCodec=" + elementCodec +
                    '}';
        }
    }

    public static class AliasOptionalFieldCodec<A> extends MapCodec<Optional<A>> {
        private final Codec<A> elementCodec;
        private final String[] names;

        public AliasOptionalFieldCodec(Codec<A> elementCodec, String[] names) {
            this.elementCodec = elementCodec;
            this.names = Arrays.stream(names).distinct().sorted().toArray(String[]::new);
        }

        @Override
        public <T> DataResult<Optional<A>> decode(DynamicOps<T> ops, MapLike<T> input) {
            for (String name : names) {
                T t = input.get(name);
                if (t == null) continue;
                DataResult<A> parsed = elementCodec.parse(ops, t);
                if (parsed.result().isPresent()) {
                    return parsed.map(Optional::of);
                }
            }
            return DataResult.success(Optional.empty());
        }

        @Override
        public <T> RecordBuilder<T> encode(Optional<A> input, DynamicOps<T> ops, RecordBuilder<T> prefix) {
            if (input.isEmpty()) return prefix;
            return prefix.add(names[0], elementCodec.encodeStart(ops, input.get()));
        }

        @Override
        public <T> Stream<T> keys(DynamicOps<T> ops) {
            return Arrays.stream(names).map(ops::createString);
        }

        @Override
        public boolean equals(Object o) {
            return o == this || (
                    o instanceof AliasOptionalFieldCodec<?> that &&
                            Arrays.equals(names, that.names) &&
                            elementCodec.equals(that.elementCodec)
            );
        }

        @Override
        public int hashCode() {
            int result = Objects.hashCode(names);
            result = 31 * result + Objects.hashCode(elementCodec);
            return result;
        }

        @Override
        public String toString() {
            return "AliasOptionalFieldCodec{" +
                    "names='" + Arrays.toString(names) + '\'' +
                    ", elementCodec=" + elementCodec +
                    '}';
        }
    }
}
