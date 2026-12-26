package com.evcar.launcher;

/** Navigation policy only. Deliberately independent of Activity and Intent APIs. */
final class RoutePolicy {
    enum Target { SEARCH, PREVIEW, WAZE, GOOGLE }
    static Target target(Say.What request, boolean inPane, boolean useGoogle) {
        if (request == Say.What.PLACE) return Target.SEARCH;
        // Even "home" is classified as WAZE by the existing voice parser.
        if (inPane) return Target.PREVIEW;
        if (request == Say.What.GMAPS) return Target.GOOGLE;
        if (request == Say.What.WAZE) return Target.WAZE;
        return useGoogle ? Target.GOOGLE : Target.WAZE;
    }

    /** Coordinates of a selected POI are more reliable than a non-unique label. */
    static String destination(String text, String point) {
        String value = point != null && !point.trim().isEmpty() ? point : text;
        return value == null || value.trim().isEmpty() ? null : value.trim();
    }

    static boolean sameRoute(String url, String text, String point) {
        if (url == null || !url.contains("/maps/dir/")) return false;
        String current = Say.to(url);
        if (point != null) return point.equals(Say.spot(url)) || point.equals(current);
        return current != null && current.equals(text);
    }
}
