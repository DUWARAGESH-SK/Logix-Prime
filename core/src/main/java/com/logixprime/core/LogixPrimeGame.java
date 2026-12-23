package com.logixprime.core;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.utils.ScreenUtils;

/**
 * Phase 2 libGDX entry point skeleton.
 * Portrait 2D map and Scene2D dashboard UI will be built here on top of the pure Java {@code :sim} module.
 */
public class LogixPrimeGame extends ApplicationAdapter {
    @Override
    public void create() {
        Gdx.app.log("LogixPrime", "Core module initialized (Phase 1 simulation core ready).");
    }

    @Override
    public void render() {
        ScreenUtils.clear(0.08f, 0.11f, 0.16f, 1f);
    }
}
