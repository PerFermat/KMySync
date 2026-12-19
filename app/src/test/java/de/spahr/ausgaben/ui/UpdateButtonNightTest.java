package de.spahr.ausgaben.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.view.View;

import androidx.test.core.app.ApplicationProvider;

import com.google.android.material.button.MaterialButton;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;

import java.util.concurrent.TimeUnit;

import de.spahr.ausgaben.R;
import de.spahr.ausgaben.db.AppDatabase;
import de.spahr.ausgaben.db.Booking;
import de.spahr.ausgaben.db.Repository;

/**
 * „Buchung ändern" im dunklen Design (Issue #16): Die gefüllte Taste bekam als Füllung die
 * Schriftfarbe der Umriss-Knöpfe, und die ist nachts Weiß – weiße Schrift auf weißem Grund.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "night")
public class UpdateButtonNightTest {

    /** Kontrastverhältnis nach WCAG, 1 (gleich) bis 21 (schwarz/weiß). */
    private static double kontrast(int a, int b) {
        double la = Color.luminance(a) + 0.05;
        double lb = Color.luminance(b) + 0.05;
        return Math.max(la, lb) / Math.min(la, lb);
    }

    @Test
    public void schriftHebtSichVonDerFuellungAb() throws Exception {
        Context ctx = ApplicationProvider.getApplicationContext();
        Repository repo = new Repository(ctx);
        long id = repo.executor().submit(() -> {
            AppDatabase db = AppDatabase.getInstance(ctx);
            db.clearAllTables();
            Booking b = new Booking();
            b.amountCents = 1234;
            b.payee = "Supermarkt";
            b.account = "Girokonto";
            b.category = "Lebensmittel";
            b.createdAt = System.currentTimeMillis();
            return db.bookingDao().insert(b);
        }).get(10, TimeUnit.SECONDS);

        Intent i = new Intent(ctx, BookingEditActivity.class)
                .putExtra(BookingEditActivity.EXTRA_BOOKING_ID, id);
        BookingEditActivity a = Robolectric.buildActivity(BookingEditActivity.class, i).setup().get();
        for (int k = 0; k < 6; k++) {
            repo.executor().submit(() -> null).get(10, TimeUnit.SECONDS);
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        }

        MaterialButton update = a.findViewById(R.id.btnUpdate);
        assertEquals(View.VISIBLE, update.getVisibility());
        int fuellung = update.getBackgroundTintList().getDefaultColor();
        int schrift = update.getCurrentTextColor();
        assertTrue("Schrift #" + Integer.toHexString(schrift) + " auf #" + Integer.toHexString(fuellung)
                + " nicht lesbar", kontrast(fuellung, schrift) >= 4.5);

        AppDatabase.getInstance(ctx).close();
    }
}
