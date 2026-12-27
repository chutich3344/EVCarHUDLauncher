package com.evcar.launcher.auto;

import android.content.Intent;

import androidx.annotation.NonNull;
import androidx.car.app.AppManager;
import androidx.car.app.CarAppService;
import androidx.car.app.CarContext;
import androidx.car.app.Screen;
import androidx.car.app.Session;
import androidx.car.app.model.Action;
import androidx.car.app.model.ActionStrip;
import androidx.car.app.model.CarIcon;
import androidx.car.app.model.OnClickListener;
import androidx.car.app.model.Template;
import androidx.car.app.navigation.model.NavigationTemplate;
import androidx.car.app.validation.HostValidator;
import androidx.core.graphics.drawable.IconCompat;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;

/** Cửa vào từ Android Auto. */
public final class CarService extends CarAppService {
    /** Chỉ nhận Android Auto của Google, không nhận app lạ. */
    @NonNull @Override public HostValidator createHostValidator() {
        return new HostValidator.Builder(getApplicationContext()).addAllowedHosts(androidx.car.app.R.array.hosts_allowlist_sample).build();
    }

    @NonNull @Override public Session onCreateSession() {
        return new Session() { @NonNull @Override public Screen onCreateScreen(@NonNull Intent i) { return new Desk(getCarContext()); } };
    }

    private static final class Desk extends Screen {
        private final CarDeck deck;

        Desk(CarContext c) {
            super(c);
            deck = new CarDeck(c);
            c.getCarService(AppManager.class).setSurfaceCallback(deck);
            getLifecycle().addObserver(new DefaultLifecycleObserver() {
                @Override public void onDestroy(@NonNull LifecycleOwner o) { deck.close(); }
            });
        }

        @NonNull @Override public Template onGetTemplate() {
            return new NavigationTemplate.Builder().setActionStrip(top(getCarContext(), deck)).setMapActionStrip(map()).build();
        }
    }

    static ActionStrip top(CarContext c, final CarDeck deck) {
        return new ActionStrip.Builder()
                .addAction(button(c, R.drawable.back, new OnClickListener() { @Override public void onClick() { deck.back(); } }))
                .addAction(button(c, R.drawable.swap, new OnClickListener() { @Override public void onClick() { deck.swap(); } }))
                .addAction(button(c, R.drawable.ratio, new OnClickListener() { @Override public void onClick() { deck.ratio(); } }))
                .build();
    }

    /** Không có nút PAN thì Android Auto không báo kéo và chụm. */
    static ActionStrip map() { return new ActionStrip.Builder().addAction(Action.PAN).build(); }

    private static Action button(CarContext c, int icon, OnClickListener go) {
        return new Action.Builder().setIcon(new CarIcon.Builder(IconCompat.createWithResource(c, icon)).build()).setOnClickListener(go).build();
    }
}
