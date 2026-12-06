package com.cyberprism.spatial

import androidx.compose.ui.unit.dp
import com.cyberprism.spatial.content.ControlDeckWindow
import com.cyberprism.spatial.content.CopilotPanelWindow
import com.cyberprism.spatial.content.HomeVolume
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.foundation.dsl.DefaultWindowContainer
import com.pico.spatial.ui.foundation.dsl.Form
import com.pico.spatial.ui.foundation.dsl.Placement
import com.pico.spatial.ui.foundation.dsl.SpatialAppScope
import com.pico.spatial.ui.foundation.dsl.WindowContainer
import com.pico.spatial.ui.foundation.dsl.WindowContainerSize

fun mainApp(scope: SpatialAppScope) =
    with(scope) {
        DefaultWindowContainer {
            PicoTheme {
                HomeVolume()
            }
        }

        WindowContainer(
            id = "cyberprism_control",
            form = Form.Planar,
            defaultSize = WindowContainerSize(width = 480.dp, height = 740.dp),
            enableMaterialBackground = true,
            placement = {
                containers.firstOrNull()?.let { Placement.left(it, 36.dp) } ?: Placement.none()
            },
        ) {
            PicoTheme {
                ControlDeckWindow()
            }
        }

        WindowContainer(
            id = "cyberprism_copilot",
            form = Form.Planar,
            defaultSize = WindowContainerSize(width = 480.dp, height = 740.dp),
            enableMaterialBackground = true,
            placement = {
                containers.firstOrNull()?.let { Placement.right(it, 36.dp) } ?: Placement.none()
            },
        ) {
            PicoTheme {
                CopilotPanelWindow()
            }
        }
    }
