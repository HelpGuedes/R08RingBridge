package com.r08.ringbridge;

/** What a gesture does on an e-reader. The names are stored, so don't rename them. */
enum PageAction {
    NONE("Nothing"),
    NEXT("Next page"),
    PREV("Previous page"),
    MIDDLE("Tap the middle"),
    BACK("Back");

    final String label;

    PageAction(String label) {
        this.label = label;
    }

    static PageAction parse(String name, PageAction fallback) {
        if (name == null) return fallback;
        try {
            return valueOf(name);
        } catch (IllegalArgumentException e) {
            return fallback;
        }
    }

    static PageAction defaultFor(String gesture) {
        switch (gesture) {
            case "slide_down":
            case "tap1": return NEXT;
            case "slide_up": return PREV;
            default: return NONE;
        }
    }
}
