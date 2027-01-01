package com.will.tvremote.core;

import java.util.Map;

/**
 * Remote keys. Each key carries the canonical Sony IRCC service name, the well-known
 * default IRCC code, and alternative names that different BRAVIA models use in
 * getRemoteControllerInfo. At runtime the code advertised by the TV itself wins.
 */
public enum Key {
    POWER("TvPower", "AAAAAQAAAAEAAAAVAw==", "PowerToggle", "Power"),
    POWER_ON("WakeUp", "AAAAAQAAAAEAAAAuAw==", "PowerOn"),
    POWER_OFF("PowerOff", "AAAAAQAAAAEAAAAvAw==", "PowerOff"),

    UP("Up", "AAAAAQAAAAEAAAB0Aw=="),
    DOWN("Down", "AAAAAQAAAAEAAAB1Aw=="),
    LEFT("Left", "AAAAAQAAAAEAAAA0Aw=="),
    RIGHT("Right", "AAAAAQAAAAEAAAAzAw=="),
    OK("Confirm", "AAAAAQAAAAEAAABlAw==", "Enter", "Select"),

    BACK("Return", "AAAAAgAAAJcAAAAjAw==", "Back"),
    HOME("Home", "AAAAAQAAAAEAAABgAw=="),
    OPTIONS("ActionMenu", "AAAAAgAAAJcAAAA2Aw==", "Options", "Menu"),
    JUMP("Jump", "AAAAAQAAAAEAAAA7Aw==", "PrevChannel", "Recall"),

    VOL_UP("VolumeUp", "AAAAAQAAAAEAAAASAw=="),
    VOL_DOWN("VolumeDown", "AAAAAQAAAAEAAAATAw=="),
    MUTE("Mute", "AAAAAQAAAAEAAAAUAw=="),
    CH_UP("ChannelUp", "AAAAAQAAAAEAAAAQAw=="),
    CH_DOWN("ChannelDown", "AAAAAQAAAAEAAAARAw=="),

    INPUT("Input", "AAAAAQAAAAEAAAAlAw==", "TvInput"),
    TV("Tv", "AAAAAQAAAAEAAAAkAw==", "TvAnalog"),

    PLAY("Play", "AAAAAgAAAJcAAAAaAw=="),
    PAUSE("Pause", "AAAAAgAAAJcAAAAZAw=="),
    STOP("Stop", "AAAAAgAAAJcAAAAYAw=="),
    REWIND("Rewind", "AAAAAgAAAJcAAAAbAw=="),
    FORWARD("Forward", "AAAAAgAAAJcAAAAcAw=="),
    PREV("Prev", "AAAAAgAAAJcAAAA8Aw=="),
    NEXT("Next", "AAAAAgAAAJcAAAA9Aw=="),

    DISPLAY("Display", "AAAAAQAAAAEAAAA6Aw==", "Info"),
    EXIT("Exit", "AAAAAQAAAAEAAABjAw=="),
    SUBTITLE("ClosedCaption", "AAAAAgAAAKQAAAAQAw==", "CC", "Subtitle"),
    SLEEP("SleepTimer", "AAAAAQAAAAEAAAA2Aw==", "Sleep"),
    HELP("Help", "AAAAAgAAAMQAAABNAw=="),

    DIGIT0("Num0", "AAAAAQAAAAEAAAAJAw=="),
    DIGIT1("Num1", "AAAAAQAAAAEAAAAAAw=="),
    DIGIT2("Num2", "AAAAAQAAAAEAAAABAw=="),
    DIGIT3("Num3", "AAAAAQAAAAEAAAACAw=="),
    DIGIT4("Num4", "AAAAAQAAAAEAAAADAw=="),
    DIGIT5("Num5", "AAAAAQAAAAEAAAAEAw=="),
    DIGIT6("Num6", "AAAAAQAAAAEAAAAFAw=="),
    DIGIT7("Num7", "AAAAAQAAAAEAAAAGAw=="),
    DIGIT8("Num8", "AAAAAQAAAAEAAAAHAw=="),
    DIGIT9("Num9", "AAAAAQAAAAEAAAAIAw=="),
    ENTER("Enter", "AAAAAQAAAAEAAAALAw==", "Num12"),

    HDMI1("InputHdmi1", "AAAAAgAAABoAAABaAw=="),
    HDMI2("InputHdmi2", "AAAAAgAAABoAAABbAw=="),
    HDMI3("InputHdmi3", "AAAAAgAAABoAAABcAw=="),
    HDMI4("InputHdmi4", "AAAAAgAAABoAAABdAw=="),

    RED("Red", "AAAAAgAAAJcAAAAlAw=="),
    GREEN("Green", "AAAAAgAAAJcAAAAmAw=="),
    YELLOW("Yellow", "AAAAAgAAAJcAAAAnAw=="),
    BLUE("Blue", "AAAAAgAAAJcAAAAkAw==");

    public final String primaryName;
    public final String defaultCode;
    private final String[] altNames;

    Key(String primaryName, String defaultCode, String... altNames) {
        this.primaryName = primaryName;
        this.defaultCode = defaultCode;
        this.altNames = altNames;
    }

    /** Resolve the IRCC code, preferring the code advertised by the TV. */
    public String code(Map<String, String> remoteInfo) {
        if (remoteInfo != null) {
            if (remoteInfo.containsKey(primaryName)) return remoteInfo.get(primaryName);
            for (String alt : altNames) {
                String v = remoteInfo.get(alt);
                if (v != null && v.length() > 0) return v;
            }
        }
        return defaultCode;
    }

    public static Key digit(int d) {
        switch (d) {
            case 0: return DIGIT0;
            case 1: return DIGIT1;
            case 2: return DIGIT2;
            case 3: return DIGIT3;
            case 4: return DIGIT4;
            case 5: return DIGIT5;
            case 6: return DIGIT6;
            case 7: return DIGIT7;
            case 8: return DIGIT8;
            default: return DIGIT9;
        }
    }
}
