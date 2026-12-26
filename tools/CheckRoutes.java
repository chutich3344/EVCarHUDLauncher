package com.evcar.launcher;

/** Run with assertions enabled against the same Java sources as the APK. */
public final class CheckRoutes {
    public static void main(String[] args) {
        String[] requests = {"Dẫn đường đến Landmark 81", "dẫn đường về nhà",
                "Dẫn đường đến Phú Mỹ bằng Waze", "Dẫn đường đến Bến Thành bằng Google Maps"};
        for (boolean google : new boolean[]{true,false}) {
            for (String text : requests) {
                Say cmd = Say.hear(text,true);
                assert cmd.what != Say.What.SONG && cmd.what != Say.What.PLACE : text;
                assert RoutePolicy.target(cmd.what,true,google) == RoutePolicy.Target.PREVIEW : text;
                assert RoutePolicy.sameRoute(Say.maps(cmd.words,true),cmd.words,null);
            }
            assert RoutePolicy.target(Say.What.PLACE,true,google) == RoutePolicy.Target.SEARCH;
            assert RoutePolicy.target(Say.What.ROUTE,false,google) ==
                    (google ? RoutePolicy.Target.GOOGLE : RoutePolicy.Target.WAZE);
        }
        assert RoutePolicy.target(Say.What.WAZE,false,true)==RoutePolicy.Target.WAZE;
        assert RoutePolicy.target(Say.What.GMAPS,false,false)==RoutePolicy.Target.GOOGLE;
        String poi="https://www.google.com/maps/place/Phuc+Long/data=!3d10.8!4d106.7";
        String point=Say.spot(poi);
        assert "10.8,106.7".equals(RoutePolicy.destination(Say.to(poi),point));
        assert !RoutePolicy.sameRoute(poi,"Phuc Long",point);
        assert RoutePolicy.sameRoute(Say.maps(point,true),"Phuc Long",point);
        assert RoutePolicy.sameRoute("https://www.google.com/maps/dir/A/B/data=!1d106.7!2d10.8","B",point);
        assert !RoutePolicy.sameRoute(Say.maps("A",true),"B",null);
        assert RoutePolicy.destination("  ",null)==null;
        System.out.println("PASS: in-pane requests, native opt-in, search, POI and repeated routes");
    }
}
