/** A lambda of two statements inside a call, and lambdas that must pass. */
final class LambdaInCall {
    /** Each kind. */
    void each(java.util.List<Integer> list) {
        list.forEach(value -> {
            list.add(value);
            list.remove(0);
        });
        Runnable kept = () -> {
            list.add(1);
            list.add(2);
        };
        list.forEach(value -> {
            list.add(value);
        });
        list.removeIf(value -> value > 3);
        list.forEach(value -> {
            for (int each = 0; each < value; each++) {
                list.add(each);
            }
        });
    }
}
