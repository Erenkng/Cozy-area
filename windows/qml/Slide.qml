import QtQuick
import QtQuick.Controls.Basic

Slider {
    id: slide
    implicitHeight: 20
    from: 0; to: 1
    focusPolicy: Qt.TabFocus
    background: Rectangle { x: 0; y: slide.height / 2 - 2; width: slide.width; height: 4; radius: 2; color: "#38FFFFFF"; Rectangle { width: slide.visualPosition * parent.width; height: 4; radius: 2; color: Theme.text } }
    handle: Rectangle { x: slide.visualPosition * (slide.width - 12); y: slide.height / 2 - 6; width: 12; height: 12; radius: 6; color: Theme.text; scale: slide.hovered || slide.pressed ? 1.15 : 1; border.width: slide.visualFocus ? 2 : 0; border.color: Theme.accent; Behavior on scale { NumberAnimation { duration: 100 } } }
    WheelHandler { onWheel: e => { slide.value = Math.max(0, Math.min(1, slide.value + (e.angleDelta.y > 0 ? 0.04 : -0.04))); slide.moved() } }
}
