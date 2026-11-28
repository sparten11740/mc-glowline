/**
 * A line indented by six spaces; javadoc's own star lines and Stonecutter's escaped comment ends are left alone.
 */
final class Indented {
      private int six;
    //? if >=26.1 {
    /*/^* A field Stonecutter comments out for another version, its javadoc's end escaped.
     ^/
    private int kept;
    *///?}
    private static final String JSON = """
        {
          "two": "spaces in, as JSON is written"
        }
        """;
}
