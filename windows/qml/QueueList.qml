import QtQuick
import QtQuick.Controls.Basic

/** Sıra: her şarkının kaçta çalacağı. Tutamaçtan sürüklenir ya da seçilip Alt+Yukarı ve Aşağı ile taşınır. */
Item {
    id: page
    readonly property var app: Theme.app
    readonly property real pad: width <= 560 ? 20 : 32
    property int from: -1
    property int to: -1
    /** Elle bırakılan satır zaten yerinde; bir daha kaydırılmaz. */
    property bool dropped: false
    ListView {
        id: list
        anchors.fill: parent
        model: page.app.queue
        boundsBehavior: Flickable.StopAtBounds
        activeFocusOnTab: true
        currentIndex: -1
        ScrollBar.vertical: ScrollBar { visible: size < 1; width: 10; padding: 2; contentItem: Rectangle { radius: 3; color: "#33FFFFFF" } }
        header: Column { x: page.pad; width: list.width - 2 * page.pad; topPadding: 10; bottomPadding: 14
            Text { text: page.app.queue.count > 0 ? "Bitiş " + page.app.endsAt : "Sıra"; color: Theme.text; font { pixelSize: 24; weight: 700; letterSpacing: -0.3 } }
            Text { text: page.app.queue.count > 0 ? page.app.queueLength : "Buradan sonrası boş. Bir listeden çal ya da sağ tıkla, Sıraya ekle."; width: parent.width; wrapMode: Text.WordWrap; color: Theme.text3; font.pixelSize: 13 } }
        footer: Item { width: 1; height: 40 }
        remove: Transition { NumberAnimation { property: "opacity"; to: 0; duration: Theme.ms(160) } }
        add: Transition { NumberAnimation { property: "opacity"; from: 0; to: 1; duration: Theme.ms(260) } }
        displaced: Transition { enabled: !page.dropped; NumberAnimation { property: "y"; duration: Theme.ms(320); easing.type: Easing.BezierSpline; easing.bezierCurve: Theme.soft } NumberAnimation { property: "opacity"; to: 1; duration: Theme.ms(120) } }
        move: Transition { enabled: !page.dropped; NumberAnimation { property: "y"; duration: Theme.ms(320); easing.type: Easing.BezierSpline; easing.bezierCurve: Theme.soft } }
        delegate: Item {
            id: item
            required property int index
            required property var model
            width: list.width; height: 48
            z: drag.active ? 5 : 0
            readonly property int shift: page.from < 0 || drag.active ? 0 : index > page.from && index <= page.to ? -48 : index < page.from && index >= page.to ? 48 : 0
            transform: Translate { y: drag.active ? drag.activeTranslation.y : item.shift; Behavior on y { enabled: page.from >= 0 && !drag.active; NumberAnimation { duration: 140; easing.type: Easing.OutCubic } } }
            Rectangle { x: page.pad - 8; width: parent.width - 2 * page.pad + 16; height: parent.height; radius: 8; color: drag.active ? Theme.surface : hover.hovered ? Theme.hover : "transparent"; border.width: drag.active || (list.activeFocus && list.currentIndex === item.index) ? 1 : 0; border.color: drag.active ? Theme.accent : "#80FFFFFF" }
            Icon { id: grip; x: page.pad - 4; anchors.verticalCenter: parent.verticalCenter; name: "grip"; size: 18; color: hover.hovered ? Theme.text2 : Theme.text3
                HoverHandler { cursorShape: Qt.OpenHandCursor }
                DragHandler {
                    id: drag
                    target: null; xAxis.enabled: false
                    onActiveChanged: { if (active) { page.from = item.index; page.to = item.index } else { const a = page.from, b = page.to; page.from = -1; if (b >= 0 && a !== b) { page.dropped = true; page.app.moveInQueue(a, b); Qt.callLater(() => page.dropped = false) } page.to = -1 } }
                    onActiveTranslationChanged: if (active) page.to = Math.max(0, Math.min(list.count - 1, page.from + Math.round(activeTranslation.y / 48)))
                } }
            Cover { x: page.pad + 24; width: 36; height: 36; anchors.verticalCenter: parent.verticalCenter; key: item.model.cover }
            Column { x: page.pad + 72; width: parent.width - x - page.pad - 84; anchors.verticalCenter: parent.verticalCenter
                Text { width: parent.width; text: item.model.title; elide: Text.ElideRight; color: Theme.text }
                Text { width: parent.width; text: item.model.artist; elide: Text.ElideRight; color: Theme.text3; font.pixelSize: 12 } }
            Text { visible: !hover.hovered; anchors { right: parent.right; rightMargin: page.pad; verticalCenter: parent.verticalCenter } text: item.model.at; color: item.model.added ? Theme.accent : Theme.text3; font.pixelSize: 13 }
            IconButton { visible: hover.hovered; anchors { right: parent.right; rightMargin: page.pad - 8; verticalCenter: parent.verticalCenter } name: "x"; size: 17; text: "Sıradan çıkar"; onClicked: page.app.dropFromQueue(item.model.item) }
            HoverHandler { id: hover }
            TapHandler { onTapped: { list.currentIndex = item.index; list.forceActiveFocus() } onDoubleTapped: page.app.jumpTo(item.model.item) }
        }
        Keys.onPressed: e => {
            const alt = e.modifiers & Qt.AltModifier, step = e.key === Qt.Key_Down ? 1 : e.key === Qt.Key_Up ? -1 : 0
            if (step) { const to = Math.max(0, Math.min(count - 1, currentIndex + step)); if (alt && currentIndex >= 0) page.app.moveInQueue(currentIndex, to); currentIndex = to; positionViewAtIndex(to, ListView.Contain) }
            else if (e.key === Qt.Key_Return && currentItem) page.app.jumpTo(currentItem.model.item)
            else if (e.key === Qt.Key_Delete && currentItem) page.app.dropFromQueue(currentItem.model.item)
            else return
            e.accepted = true
        }
    }
}
