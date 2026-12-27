package com.evcar.launcher.auto;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.graphics.SurfaceTexture;
import android.view.Surface;

import androidx.car.app.SurfaceContainer;
import androidx.car.app.navigation.model.NavigationTemplate;
import androidx.car.app.testing.TestCarContext;
import androidx.test.core.app.ApplicationProvider;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class CarDeckTest {
    private final TestCarContext car = TestCarContext.createCarContext(ApplicationProvider.getApplicationContext());

    /** Cả vòng đời khi chưa có Shizuku: hiện ô, chạm, kéo, đổi bên, mất hình rồi có lại, đóng. */
    @Test public void deckLivesThroughACarSession() {
        CarDeck deck = new CarDeck(car);
        SurfaceContainer c = new SurfaceContainer(new Surface(new SurfaceTexture(1)), 1280, 720, 160);
        deck.onSurfaceAvailable(c);
        ShadowLooper.idleMainLooper();
        assertEquals(1280, CarDeck.carW);
        int before = CarDeck.taps;
        deck.onClick(900, 300);
        assertEquals(before + 1, CarDeck.taps);
        deck.onScroll(0, 40); deck.onFling(0, 900); deck.onScale(100, 100, 1.2f); deck.onScale(-1, -1, .8f);
        deck.swap(); deck.ratio(); deck.ratio(); deck.back();
        ShadowLooper.idleMainLooper();
        deck.onSurfaceDestroyed(c);
        deck.onSurfaceAvailable(new SurfaceContainer(new Surface(new SurfaceTexture(2)), 800, 480, 140));
        ShadowLooper.idleMainLooper();
        deck.close();
        deck.onClick(5, 5); deck.onScroll(1, 1); deck.close();
        ShadowLooper.idleMainLooper();
    }

    @Test public void templateIsAccepted() {
        CarService s = Robolectric.buildService(CarService.class).get();
        assertNotNull(s.createHostValidator());
        assertTrue(s.createHostValidator().getAllowedHosts().containsKey("com.google.android.projection.gearhead"));
        assertNotNull(new NavigationTemplate.Builder().setActionStrip(CarService.top(car, new CarDeck(car))).setMapActionStrip(CarService.map()).build());
    }

    @Test public void phoneScreenOpens() { assertNotNull(Robolectric.buildActivity(MainActivity.class).setup().get()); }
}
