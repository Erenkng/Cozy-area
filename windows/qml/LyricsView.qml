import QtQuick
import QtQuick.Controls.Basic

/** Sözler: söylenen satır çalma çizgisinin karşısında durur, ötekiler çevresinde küçülür. */
Item {
    id: view
    property bool wide: false
    /** Çalma çizgisinin bu öğedeki yeri. */
    property real head: 0
    readonly property var app: Theme.app
    readonly property var lines: app.lyrics
    readonly property bool beside: wide && app.translated && width > 700
    readonly property real side: Math.max(560, width * 0.6)
    readonly property real room: (beside ? side - 32 : width) - 8
    readonly property var sizes: wide ? [54, 25, 19] : [27, 18, 15.5]
    property real off: 0
    property bool moving: false
    clip: true

    function place(animated) {
        const n = rows.count
        if (!app.synced || !n) return
        moving = animated
        const now = app.line, mid = Math.max(0, now)
        const scaleOf = (i, it) => (i === mid && now >= 0 ? it.big : Math.min((Math.abs(i - mid) <= 1 ? sizes[1] : sizes[2]) / sizes[0], it.big))
        const put = (i, it, y, s) => { it.scale = s; it.y = y - it.height / 2; it.far = Math.abs(i - mid); it.active = i === mid && now >= 0 }
        const tall = (it, s, i) => it.height * s * (i === mid ? 1.06 : 1.16) + (lines[i].text === "" ? sizes[2] * 0.4 : 0)
        const m = rows.itemAt(mid)
        if (!m) return
        const ms = scaleOf(mid, m)
        put(mid, m, 0, ms)
        const extra = !beside && now >= 0 && lines[mid].translation ? sizes[1] * 1.35 : 0
        let y = -tall(m, ms, mid) / 2
        for (let i = mid - 1; i >= 0; i--) { const it = rows.itemAt(i), s = scaleOf(i, it), h = tall(it, s, i); put(i, it, y - h / 2, s); y -= h }
        y = tall(m, ms, mid) / 2 + extra
        for (let i = mid + 1; i < n; i++) { const it = rows.itemAt(i), s = scaleOf(i, it), h = tall(it, s, i); put(i, it, y + h / 2, s); y += h }
    }
    onWidthChanged: Qt.callLater(place, false)
    onWideChanged: Qt.callLater(place, false)
    onLinesChanged: { off = 0; Qt.callLater(place, false); arrive.restart() }
    NumberAnimation { id: arrive; target: view; property: "opacity"; from: 0; to: 1; duration: Theme.ms(420); easing.type: Easing.OutQuad }
    Component.onCompleted: Qt.callLater(place, false)
    Connections { target: view.app; function onLineChanged() { view.place(true) } }

    Item {
        visible: view.app.synced
        width: parent.width
        y: view.head + view.off
        Repeater {
            id: rows
            model: view.app.synced ? view.lines : []
            delegate: Item {
                id: row
                required property var modelData
                required property int index
                property bool active: false
                property int far: 9
                /** Uzun satır önce küçülür, yine sığmazsa kırılır. */
                readonly property real big: measure.implicitWidth <= view.room ? 1 : Math.max(view.room / measure.implicitWidth, Math.min(view.sizes[0] * 0.72, 30) / view.sizes[0])
                width: label.width; height: label.height
                transformOrigin: Item.Left
                // Dalga gibi: söylenen satırdan uzaktakiler biraz sonra kayar.
                Behavior on y { enabled: view.moving; SequentialAnimation { PauseAnimation { duration: Theme.ms(Math.min(7, row.far) * 18) } NumberAnimation { duration: Theme.ms(520); easing.type: Easing.BezierSpline; easing.bezierCurve: Theme.soft } } }
                Behavior on scale { enabled: view.moving; NumberAnimation { duration: Theme.ms(460); easing.type: Easing.BezierSpline; easing.bezierCurve: Theme.soft } }
                Text { id: measure; visible: false; text: row.modelData.text; font: label.font }
                Text {
                    id: label
                    width: Math.min(Math.ceil(implicitWidth) + 2, Math.ceil(view.room / row.big) + 2)
                    wrapMode: Text.WordWrap
                    lineHeight: 1.12
                    textFormat: row.active && row.modelData.words.length ? Text.StyledText : Text.PlainText
                    /** Kelime zamanı varsa söylenen kelimeler beyaz; yoksa satır bütün. */
                    readonly property int sung: { if (!row.active || !row.modelData.words.length) return -1; const t = view.app.position, w = row.modelData.words; let n = 0; while (n < w.length && w[n].ms <= t) n++; return n }
                    text: { if (sung < 0) return row.modelData.text; const esc = s => s.replace(/&/g, "&amp;").replace(/</g, "&lt;"); const w = row.modelData.words; const a = w.slice(0, sung).map(x => esc(x.text)).join(" "), b = w.slice(sung).map(x => esc(x.text)).join(" "); return a + (a && b ? " " : "") + (b ? "<font color=\"#85F5F5F7\">" + b + "</font>" : "") }
                    color: Theme.text
                    opacity: row.active ? 1 : hover.hovered ? 0.95 : row.far === 1 ? 0.72 : 0.5
                    Behavior on opacity { NumberAnimation { duration: Theme.ms(380); easing.type: Easing.OutQuad } }
                    font { pixelSize: view.sizes[0]; weight: row.active ? 700 : 600; letterSpacing: -0.3 }
                }
                Text { visible: opacity > 0; opacity: !view.beside && row.active && text !== "" ? 0.85 : 0; Behavior on opacity { NumberAnimation { duration: Theme.ms(row.active ? 340 : 80) } } y: label.height + 2; width: view.room; text: row.modelData.translation; elide: Text.ElideRight; color: Theme.text; font.pixelSize: view.sizes[1] }
                Text {
                    visible: view.beside
                    x: view.side / row.scale; anchors.verticalCenter: parent.verticalCenter
                    width: (view.width - view.side - 8) / row.scale; wrapMode: Text.WordWrap
                    text: row.modelData.translation; color: Theme.text; opacity: row.active ? 1 : 0.55
                    font.pixelSize: (row.active ? 23 : 15.5) / row.scale
                }
                HoverHandler { id: hover; cursorShape: Qt.PointingHandCursor }
                TapHandler { onTapped: { view.off = 0; view.app.seek(row.modelData.ms + 20) } }
            }
        }
    }
    WheelHandler { enabled: view.app.synced; onWheel: e => { view.off = Math.max(-4000, Math.min(4000, view.off + e.angleDelta.y * 0.7)); back.restart() } }
    Timer { id: back; interval: 3500; onTriggered: view.off = 0 }
    Behavior on off { NumberAnimation { duration: Theme.ms(260); easing.type: Easing.OutCubic } }

    // Zamansız söz ve sözsüz şarkı.
    ScrollView {
        id: plain
        visible: !view.app.synced && view.lines.length > 0
        anchors { fill: parent; topMargin: 18 }
        contentWidth: availableWidth
        Column { width: plain.availableWidth; spacing: 0
            Text { text: "Bu sözlerin zamanı yok, şarkıyla kaymaz."; color: Theme.text3; font.pixelSize: 13; bottomPadding: 12 }
            Repeater { model: plain.visible ? view.lines : []; Text { required property var modelData; width: plain.availableWidth; wrapMode: Text.WordWrap; text: modelData.text || " "; color: Theme.text2; font.pixelSize: 17; lineHeight: 1.45 } } }
    }
    Column {
        visible: view.app.hasSong && view.lines.length === 0
        y: 24; width: parent.width; spacing: 6
        Text { text: "Bu şarkının sözü yok"; color: Theme.text2; font.pixelSize: 17 }
        Text { width: parent.width; wrapMode: Text.WordWrap; text: "Dosyanın yanına aynı adla bir .lrc koyarsan burada görünür."; color: Theme.text3; font.pixelSize: 13 }
    }
}
