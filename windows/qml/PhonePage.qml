import QtQuick
import QtQuick.Controls.Basic
import QtQuick.Shapes

/** Telefon bağlama: ev ağındaki profiller, seçilince iki ekranda aynı dört rakam, onaylanınca yukarıdan inen ışık. */
Item {
    id: page
    readonly property var app: Theme.app
    readonly property var phone: app.phone
    readonly property bool paired: phone.name !== undefined
    /** Eşliyken başka telefon aramak için. */
    property bool another: false
    readonly property bool searching: !paired || another
    readonly property var chosen: app.guests.find(g => g.id === app.asking) || null
    clip: true
    onSearchingChanged: app.findPhones(searching)
    Component.onCompleted: app.findPhones(searching)
    Component.onDestruction: app.findPhones(false)
    Connections { target: page.app; function onLinked() { page.another = false; fall.restart() } }

    // Üstten inen ışık: önce ince bir çizgi, sonra bütün sayfaya yayılır ve söner.
    Item {
        id: light
        property real level: 0
        property real reach: 0
        anchors.fill: parent; visible: level > 0.005; opacity: level
        readonly property color ink: page.paired ? page.phone.color : "#7FB2FF"
        Rectangle { width: parent.width; height: parent.height * light.reach; gradient: Gradient { GradientStop { position: 0; color: Qt.alpha(light.ink, 0.62) } GradientStop { position: 0.35; color: Qt.alpha(light.ink, 0.20) } GradientStop { position: 1; color: Qt.alpha(light.ink, 0) } } }
        Shape {
            anchors.horizontalCenter: parent.horizontalCenter; y: -height / 2; width: parent.width * 1.1; height: parent.height * 1.3 * light.reach
            ShapePath { strokeWidth: 0; strokeColor: "transparent"
                fillGradient: RadialGradient { centerX: light.width * 0.55; centerY: light.height * 0.65 * light.reach; focalX: centerX; focalY: centerY; centerRadius: Math.max(1, light.height * 0.65 * light.reach); GradientStop { position: 0; color: Qt.alpha(light.ink, 0.75) } GradientStop { position: 0.4; color: Qt.alpha(light.ink, 0.24) } GradientStop { position: 1; color: Qt.alpha(light.ink, 0) } }
                PathRectangle { width: light.width * 1.1; height: Math.max(1, light.height * 1.3 * light.reach) } }
        }
        Rectangle { width: parent.width * Math.min(1, light.reach * 2.4); height: 3; anchors.horizontalCenter: parent.horizontalCenter; radius: 2; color: Qt.lighter(light.ink, 1.25) }
        SequentialAnimation {
            id: fall
            ParallelAnimation {
                NumberAnimation { target: light; property: "level"; from: 0; to: 1; duration: Theme.ms(260); easing.type: Easing.OutQuad }
                NumberAnimation { target: light; property: "reach"; from: 0; to: 1; duration: Theme.ms(1150); easing.type: Easing.BezierSpline; easing.bezierCurve: Theme.soft }
            }
            PauseAnimation { duration: 900 }
            NumberAnimation { target: light; property: "level"; to: 0; duration: Theme.ms(1300); easing.type: Easing.InOutQuad }
        }
    }

    // Aranırken usulca yayılan halkalar; ekran kartında çizilir.
    component Ripples: Item {
        id: ripples
        property color ink: "#7FB2FF"
        property real from: 60
        property real to: 190
        property bool on: true
        width: 1; height: 1
        Repeater { model: 3
            Rectangle {
                id: ring
                required property int index
                property real t: Theme.motion ? 0 : (index + 1) / 4
                readonly property real r: ripples.from + (ripples.to - ripples.from) * t
                x: -r; y: -r; width: 2 * r; height: 2 * r; radius: r; color: "transparent"; antialiasing: true
                border.width: 1.5; border.color: ripples.ink; opacity: ripples.on ? 0.5 * (1 - t) * Math.min(1, t * 8) : 0
                SequentialAnimation on t { running: Theme.motion && ripples.on && page.visible; loops: Animation.Infinite; PauseAnimation { duration: ring.index * 900 } NumberAnimation { from: 0; to: 1; duration: 2700; easing.type: Easing.OutQuad } PauseAnimation { duration: (2 - ring.index) * 900 } }
            }
        }
    }

    // Aranıyor.
    Item {
        anchors.fill: parent
        opacity: page.searching && !page.chosen ? 1 : 0; visible: opacity > 0
        Behavior on opacity { NumberAnimation { duration: Theme.ms(240) } }
        Column {
            anchors.horizontalCenter: parent.horizontalCenter; y: Math.max(12, parent.height * 0.07); width: Math.min(460, parent.width - 40); spacing: 8
            Text { width: parent.width; horizontalAlignment: Text.AlignHCenter; text: page.app.guests.length ? "Hangisi sensin?" : "Telefonunu bağla"; color: Theme.text; font { pixelSize: 28; weight: 700; letterSpacing: -0.4 } }
            Text { width: parent.width; horizontalAlignment: Text.AlignHCenter; wrapMode: Text.WordWrap; color: Theme.text2; lineHeight: 1.15
                text: page.app.guests.length ? "Profiline tıkla, telefonunda ışık yansın." : "Telefonunda Müzik’i aç. İkisi aynı Wi-Fi’de olunca profilin burada belirir." }
        }
        Item {
            x: parent.width / 2; y: parent.height * 0.54
            Ripples { from: page.app.guests.length ? 110 : 44; to: Math.min(page.width * 0.46, page.height * 0.34, 260) }
            Rectangle { visible: !page.app.guests.length; x: -44; y: -44; width: 88; height: 88; radius: 44; color: "#7FB2FF"; Icon { anchors.centerIn: parent; name: "phone"; size: 42; color: "#141416" } }
            Row {
                visible: page.app.guests.length > 0
                anchors.centerIn: parent; spacing: 28
                Repeater {
                    model: page.app.guests
                    AbstractButton {
                        id: guest
                        required property var modelData
                        required property int index
                        width: 128; height: 176; hoverEnabled: true; focusPolicy: Qt.TabFocus
                        Accessible.name: modelData.name
                        onClicked: page.app.askPhone(modelData.id)
                        scale: 0; opacity: 0
                        Component.onCompleted: arrive.start()
                        SequentialAnimation { id: arrive; PauseAnimation { duration: guest.index * 70 } ParallelAnimation { NumberAnimation { target: guest; property: "scale"; from: 0.6; to: 1; duration: Theme.ms(520); easing.type: Easing.OutBack; easing.overshoot: 1.1 } NumberAnimation { target: guest; property: "opacity"; to: 1; duration: Theme.ms(260) } } }
                        background: null
                        contentItem: Item {
                            Rectangle { x: 0; width: 128; height: 128; radius: 64; color: "transparent"; border.width: 2; border.color: "#FFFFFF"; opacity: guest.hovered || guest.visualFocus ? 1 : 0; scale: guest.hovered || guest.visualFocus ? 1 : 0.94; Behavior on opacity { NumberAnimation { duration: Theme.ms(160) } } Behavior on scale { NumberAnimation { duration: Theme.ms(260); easing.type: Easing.OutCubic } } }
                            Avatar { x: 8; y: 8; width: 112; height: 112; name: guest.modelData.name; ink: guest.modelData.color; photo: guest.modelData.photo; scale: guest.down ? 0.95 : 1; Behavior on scale { NumberAnimation { duration: Theme.ms(140) } } }
                            Text { y: 134; width: parent.width; horizontalAlignment: Text.AlignHCenter; elide: Text.ElideRight; text: guest.modelData.name; color: Theme.text; font { pixelSize: 16; weight: 600 } }
                            Text { y: 156; width: parent.width; horizontalAlignment: Text.AlignHCenter; elide: Text.ElideRight; text: guest.modelData.model; color: Theme.text3; font.pixelSize: 12 }
                        }
                    }
                }
            }
        }
        PillButton { visible: page.paired; anchors { horizontalCenter: parent.horizontalCenter; bottom: parent.bottom; bottomMargin: 28 } text: "Vazgeç"; onClicked: page.another = false }
    }

    // Telefonda onay bekleniyor.
    Item {
        id: asking
        property var who: page.chosen
        onWhoChanged: if (who) keep = who
        property var keep: ({ name: "", color: "#7FB2FF", photo: "" })
        anchors.fill: parent
        opacity: page.chosen ? 1 : 0; visible: opacity > 0
        Behavior on opacity { NumberAnimation { duration: Theme.ms(240) } }
        Ripples { x: parent.width / 2; y: parent.height * 0.24 + 10; ink: asking.keep.color; from: 66; to: 122; on: asking.visible }
        Avatar { anchors.horizontalCenter: parent.horizontalCenter; y: parent.height * 0.24 - 54; width: 128; height: 128; name: asking.keep.name; ink: asking.keep.color; photo: asking.keep.photo; scale: page.chosen ? 1 : 0.8; Behavior on scale { NumberAnimation { duration: Theme.ms(420); easing.type: Easing.OutCubic } } }
        Column {
            anchors.horizontalCenter: parent.horizontalCenter; y: parent.height * 0.24 + 136; width: Math.min(440, parent.width - 40); spacing: 10
            Text { width: parent.width; horizontalAlignment: Text.AlignHCenter; wrapMode: Text.WordWrap; text: "Telefonunda Onayla’ya dokun"; color: Theme.text; font { pixelSize: 26; weight: 700; letterSpacing: -0.3 } }
            Text { width: parent.width; horizontalAlignment: Text.AlignHCenter; wrapMode: Text.WordWrap; text: "Telefonda da aynı rakamlar yazmalı:"; color: Theme.text2 }
            Row { anchors.horizontalCenter: parent.horizontalCenter; spacing: 8; topPadding: 6; bottomPadding: 14
                Repeater { model: 4
                    Rectangle { required property int index; width: 56; height: 68; radius: 12; color: "#14FFFFFF"
                        Text { id: digit; anchors.centerIn: parent; text: code.shown[parent.index] || ""; color: Theme.text; font { pixelSize: 36; weight: 700 } } } } }
            QtObject { id: code; property string shown; property string now: page.app.askCode; onNowChanged: if (now) shown = now; Component.onCompleted: shown = now }
            PillButton { anchors.horizontalCenter: parent.horizontalCenter; text: "Vazgeç"; onClicked: page.app.cancelAsk() }
        }
    }

    // Bağlı.
    Column {
        id: card
        opacity: page.searching ? 0 : 1; visible: opacity > 0
        Behavior on opacity { NumberAnimation { duration: Theme.ms(320) } }
        anchors.horizontalCenter: parent.horizontalCenter; y: Math.max(16, parent.height * 0.12); width: Math.min(460, parent.width - 40); spacing: 10
        Avatar { anchors.horizontalCenter: parent.horizontalCenter; width: 128; height: 128; name: page.phone.name || ""; ink: page.phone.color || "#7FB2FF"; photo: page.phone.photo || "" }
        Text { width: parent.width; topPadding: 6; horizontalAlignment: Text.AlignHCenter; elide: Text.ElideRight; text: page.phone.name || ""; color: Theme.text; font { pixelSize: 28; weight: 700; letterSpacing: -0.4 } }
        Row { anchors.horizontalCenter: parent.horizontalCenter; spacing: 8
            Rectangle { width: 9; height: 9; radius: 5; anchors.verticalCenter: parent.verticalCenter; color: page.phone.connected ? "#7BE0A4" : "#5E5E66"; Behavior on color { ColorAnimation { duration: Theme.ms(400) } } }
            Text { text: page.phone.connected ? page.phone.at ? "Bağlı · son eşitleme " + page.phone.at : "Bağlı, eşitleniyor" : "Şu an görünmüyor"; color: Theme.text2 } }
        Text { width: parent.width; topPadding: 4; bottomPadding: 10; horizontalAlignment: Text.AlignHCenter; wrapMode: Text.WordWrap; lineHeight: 1.15; color: Theme.text3
            text: page.phone.connected ? "Listelerin ve beğenilerin iki yerde aynı kalır. Bir tarafta sildiğin liste ötekinden de kalkar; müzik dosyalarına dokunulmaz." : "Telefonunda Müzik açıkken ya da çalarken, aynı Wi-Fi’de kendiliğinden bağlanır." }
        Row { anchors.horizontalCenter: parent.horizontalCenter; spacing: 8
            PillButton { name: "refresh"; text: "Şimdi eşitle"; enabled: !!page.phone.connected; opacity: enabled ? 1 : 0.5; onClicked: page.app.syncNow() }
            PillButton { name: "phone"; text: "Başka telefon"; onClicked: page.another = true }
            PillButton { quiet: true; text: "Bağı kaldır"; onClicked: leave.open() } }
    }
    Sheet { id: leave; title: "Bağı kaldır"; text: "Listelerin iki tarafta da kalır, artık eşitlenmez. Yeniden bağlanmak için telefonda yine onay gerekir."; accept: "Kaldır"; onAccepted: page.app.forgetPhone() }
}
