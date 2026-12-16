package com.r08.ringbridge;

/** Dot patterns: a 5x7 letter font, arrows and the tab icons. '#' is a lit dot. */
final class Dots {
    static final String[] UP = {"  #  ", " ### ", "# # #", "  #  ", "  #  ", "  #  ", "  #  "};
    static final String[] DOWN = {"  #  ", "  #  ", "  #  ", "  #  ", "# # #", " ### ", "  #  "};
    static final String[] LEFT = {"  #    ", " #     ", "#######", " #     ", "  #    "};
    static final String[] RIGHT = {"    #  ", "     # ", "#######", "     # ", "    #  "};
    static final String[] TAP = {" ## ", "####", "####", " ## "};

    static final String[] TAB_HOME = {"  ###  ", " #   # ", "#     #", "#     #", "#     #", " #   # ", "  ###  "};
    static final String[] TAB_GESTURES = {"     # ", "    ###", "     # ", "##   # ", "##   # ", "     # ", "     # "};
    static final String[] TAB_SETUP = {"  #    ", "#######", "  #    ", "       ", "    #  ", "#######", "    #  "};

    /**
     * The ring in 3D: a tilted band lit from the upper left. 3 = lit, 2 and 1 = half and deep shade,
     * R = the red dot on the touch area. Worked out from a hollow cylinder, then fixed here.
     */
    static final String[] RING = {
            "   33333   ", "  RR11123  ", " RR 111123 ", "333   1113 ", "333    1113", "3333   1113",
            "3333    113", " 3223   123", " 221133 33 ", "  1111123  ", "   11111   "};

    static final String[] PHONE = {
            " ##### ", "#     #", "#     #", "#     #", "#     #", "#     #",
            "#     #", "#     #", "#     #", "#     #", " ##### "};
    /**
     * The glasses in 3D, seen from the front left: projected from the model of the MemoMind One "Archive"
     * frame, lenses left out. 3 = front, 2 = near temple, 1 = far temple.
     */
    static final String[] GLASSES = {
            "                  1111 ", "                 11111 ", "2               3333333", "22 3  333333333311   33",
            "2223333    333311    3 ", " 2233      3  3      3 ", "  2 3      3  3     3  ", "    3      3   3   3   ",
            "     3    3     333    ", "      3333             "};

    /** A tablet or e-reader in 3D. 3 = front edge, 2 = side, 1 = lines of text. */
    static final String[] READER = {
            " 33333333", "23      3", "23 1111 3", "23      3", "23 1111 3", "23      3", "23 1111 3",
            "23      3", "23 11   3", "23      3", "23      3", "233333333", "22222222 "};

    private static final String LETTERS = " -ABCDEFGHIJKLMNOPQRSTUVWXYZ";
    /** Five columns per letter, lowest bit at the top. */
    private static final int[][] FONT = {
            {0, 0, 0, 0, 0}, {0x08, 0x08, 0x08, 0x08, 0x08},
            {0x7E, 0x11, 0x11, 0x11, 0x7E}, {0x7F, 0x49, 0x49, 0x49, 0x36}, {0x3E, 0x41, 0x41, 0x41, 0x22},
            {0x7F, 0x41, 0x41, 0x22, 0x1C}, {0x7F, 0x49, 0x49, 0x49, 0x41}, {0x7F, 0x09, 0x09, 0x09, 0x01},
            {0x3E, 0x41, 0x49, 0x49, 0x7A}, {0x7F, 0x08, 0x08, 0x08, 0x7F}, {0x00, 0x41, 0x7F, 0x41, 0x00},
            {0x20, 0x40, 0x41, 0x3F, 0x01}, {0x7F, 0x08, 0x14, 0x22, 0x41}, {0x7F, 0x40, 0x40, 0x40, 0x40},
            {0x7F, 0x02, 0x0C, 0x02, 0x7F}, {0x7F, 0x04, 0x08, 0x10, 0x7F}, {0x3E, 0x41, 0x41, 0x41, 0x3E},
            {0x7F, 0x09, 0x09, 0x09, 0x06}, {0x3E, 0x41, 0x51, 0x21, 0x5E}, {0x7F, 0x09, 0x19, 0x29, 0x46},
            {0x46, 0x49, 0x49, 0x49, 0x31}, {0x01, 0x01, 0x7F, 0x01, 0x01}, {0x3F, 0x40, 0x40, 0x40, 0x3F},
            {0x1F, 0x20, 0x40, 0x20, 0x1F}, {0x3F, 0x40, 0x38, 0x40, 0x3F}, {0x63, 0x14, 0x08, 0x14, 0x63},
            {0x07, 0x08, 0x70, 0x08, 0x07}, {0x61, 0x51, 0x49, 0x45, 0x43}
    };

    private Dots() {
    }

    static int[] letter(char c) {
        return FONT[Math.max(0, LETTERS.indexOf(c))];
    }
}
