package co.humanome.app.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import co.humanome.app.body.BodyController
import kotlin.math.pow

/**
 * One finger turns the body, two move and zoom it, a tap picks a part, and a mouse wheel zooms. `left` is where this element
 * starts on the surface the body is drawn on.
 */
fun Modifier.turnsBody(body: BodyController, left: () -> Int): Modifier = this
    .semantics { contentDescription = "3D body. Drag to turn, pinch to zoom, tap a part to name it." }
    .pointerInput(body) {
        awaitPointerEventScope {
            while (true) {
                val e = awaitPointerEvent()
                if (e.type == PointerEventType.Scroll) body.zoom(1.12f.pow(-e.changes.first().scrollDelta.y))
            }
        }
    }
    .pointerInput(body) {
        awaitEachGesture {
            val down = awaitFirstDown()
            val speed = VelocityTracker()
            speed.addPosition(down.uptimeMillis, down.position)
            var travel = Offset.Zero
            var dragging = false
            var fingers = 1
            var last = down
            while (true) {
                val e = awaitPointerEvent()
                val held = e.changes.filter { it.pressed }
                last = e.changes.firstOrNull { it.id == down.id } ?: last
                if (held.isEmpty()) break
                if (held.size > 1) {
                    if (fingers == 1) speed.resetTracking()
                    if (!dragging) body.touch(true)
                    dragging = true
                    val pan = e.calculatePan()
                    body.move(pan.x, pan.y)
                    body.zoom(e.calculateZoom())
                } else {
                    val step = held[0].positionChange()
                    travel += step
                    if (!dragging && travel.getDistance() > viewConfiguration.touchSlop) {
                        dragging = true
                        body.touch(true)
                    }
                    if (dragging && fingers == 1) {
                        body.turn(step.x, step.y)
                        speed.addPosition(held[0].uptimeMillis, held[0].position)
                    }
                }
                fingers = held.size
                e.changes.forEach { it.consume() }
            }
            if (dragging) {
                body.touch(false)
                val v = speed.calculateVelocity()
                if (fingers == 1 && Offset(v.x, v.y).getDistance() > 60) body.fling(v.x, v.y)
            } else if (last.uptimeMillis - down.uptimeMillis < 600) {
                body.tap(down.position.x + left(), down.position.y)
            }
        }
    }
