package com.noirm.client.creator;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/** Who you are so far, as you wrote it. Kept while the screen is closed and opened again (the pause menu); gone with the session. */
public final class Life {
    String name = "";
    String dream = "";
    /** The shape picked for the chakra; "": as it is born. */
    String chakra = "";
    /** Moment to choice. */
    final Map<String, String> answers = new LinkedHashMap<>();
    /** The blood the draft was last coloured for, and the clan's sign it was given then. */
    String colouredFor = "";
    com.noirm.creator.ClanMarks.Mark mark;
    CreatorScreen.Step step;
    boolean quick;
    /** What the scroll has already shown. */
    final Set<String> seen = new HashSet<>();
    CreatorScreen.Pose pose = CreatorScreen.Pose.STAND;
    Dojo.Light light = Dojo.Light.SUNSET;
}
