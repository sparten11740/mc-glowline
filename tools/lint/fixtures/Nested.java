/** Loops and ifs nested three deep, and code nested only two deep that must pass. */
final class Nested {
    /** Three deep. */
    void tooDeep(int[] values) {
        for (int value : values) {
            if (value > 0) {
                while (value > 1) {
                    value--;
                }
            }
        }
    }

    /** Two deep, an else-if chain, a do's while, a lambda in a condition, a switch and a try. */
    void deepEnough(int[] values, java.util.List<Integer> list) {
        for (int value : values) {
            if (list.stream().anyMatch(each -> each == value)) {
                list.add(value);
            } else if (value < 0) {
                list.remove(0);
            }
        }
        do {
            list.clear();
        } while (list.size() > 0);
        switch (values.length) {
            case 0 -> {
                list.add(1);
            }
            default -> {
                list.add(2);
            }
        }
        try {
            if (list.isEmpty()) {
                list.add(3);
            }
        } finally {
            list.clear();
        }
    }
}
