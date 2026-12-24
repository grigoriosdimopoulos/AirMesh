package com.airmesh.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.airmesh.ui.hermes.Caduceus
import com.airmesh.ui.hermes.CaduceusPose
import com.airmesh.ui.hermes.Coin
import com.airmesh.ui.hermes.DeliveryMark
import com.airmesh.ui.hermes.Halo
import com.airmesh.ui.hermes.Medal
import com.airmesh.ui.hermes.WaitingFeather
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class KitTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun caduceus() {
        compose.show {
            Column(Modifier.fillMaxSize(), Arrangement.SpaceEvenly, Alignment.CenterHorizontally) {
                Caduceus({ CaduceusPose() }, Modifier.size(390.dp), glow = 1f)
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
                    Caduceus({ CaduceusPose(wings = 0.2f) }, Modifier.size(120.dp))
                    Caduceus({ CaduceusPose(wings = 0.6f, snakes = 0.6f) }, Modifier.size(120.dp))
                    Caduceus({ CaduceusPose(beat = 1.5f, beatSize = 1f) }, Modifier.size(120.dp))
                }
            }
        }
        compose.shoot("kit-caduceus", 1f)
    }

    @Test
    fun medals() {
        compose.show {
            Column(Modifier.fillMaxSize(), Arrangement.SpaceEvenly, Alignment.CenterHorizontally) {
                Medal(2, 0.4f, Modifier.size(330.dp))
                Row { Medal(0, 0f, Modifier.size(180.dp)); Medal(5, 1f, Modifier.size(180.dp)) }
                WaitingFeather(Modifier.size(160.dp))
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
                    for (step in 0..3) DeliveryMark(step, "", height = 40.dp)
                }
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
                    Coin("Άννα", halo = Halo.LINKED)
                    Coin("Βασίλης", halo = Halo.AROUND)
                    Coin("🦉", size = 70.dp)
                    Coin("Γιώργος")
                    Coin("δήμητρα", size = 34.dp)
                }
            }
        }
        compose.mainClock.advanceTimeBy(3_000)
        compose.shoot("kit-medals", 1f)
    }
}
