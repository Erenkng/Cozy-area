import QtQuick

/** Çalan şarkının yanı: kapak zemine erir, altında ad ve sözler. */
Rectangle {
    id: side
    required property var window
    property bool wide: false
    property real top0
    property real head
    readonly property var app: Theme.app
    color: Theme.songGround
    clip: true

    Item {
        id: art
        anchors.right: parent.right
        y: 48
        width: side.wide ? Math.min(560, side.width * 0.6) : side.width
        height: side.top0 - 68
        clip: true
        Image {
            id: picture
            width: parent.width; height: width; y: -width * (side.wide ? 0.26 : 0.24)
            source: side.app.cover ? side.app.coverDir + side.app.cover + ".jpg" : ""
            asynchronous: true; mipmap: true; fillMode: Image.PreserveAspectCrop
            opacity: status === Image.Ready ? 1 : 0
            Behavior on opacity { NumberAnimation { duration: 320 } }
        }
        // Eriyen kenar: zemin düz olduğu için maske gerekmez.
        component Melt: Gradient { property color c: Theme.songGround; GradientStop { position: 0; color: Qt.alpha(c, 0) } GradientStop { position: 0.2; color: Qt.alpha(c, 0.07) } GradientStop { position: 0.4; color: Qt.alpha(c, 0.26) } GradientStop { position: 0.6; color: Qt.alpha(c, 0.55) } GradientStop { position: 0.8; color: Qt.alpha(c, 0.84) } GradientStop { position: 1; color: c } }
        Rectangle { visible: picture.opacity > 0; width: parent.width; anchors.bottom: parent.bottom; height: parent.height * 0.62; gradient: Melt {} }
        Rectangle { visible: side.wide && picture.opacity > 0; rotation: 90; width: parent.height; height: parent.width * 0.75; x: height / 2 - width / 2; y: width / 2 - height / 2; gradient: Melt {} }
    }

    Item {
        id: names
        x: 24; width: side.width - 24 - (side.wide ? 24 : 16)
        y: side.wide ? 62 : side.top0 - 74
        height: side.wide ? 96 : 56
        visible: side.app.hasSong
        Column {
            width: parent.width - tools.width - 12
            Text { width: parent.width; text: side.app.title; elide: Text.ElideRight; wrapMode: side.wide ? Text.WordWrap : Text.NoWrap; maximumLineCount: side.wide ? 2 : 1; color: Theme.text; font { pixelSize: side.wide ? 48 : 28; weight: 700; letterSpacing: -0.4 } fontSizeMode: side.wide ? Text.HorizontalFit : Text.FixedSize; minimumPixelSize: 30; lineHeight: 1.08 }
            Text { width: parent.width; text: side.app.artist || "Bilinmeyen sanatçı"; elide: Text.ElideRight; color: Theme.text2; font.pixelSize: side.wide ? 18 : 14; HoverHandler { enabled: side.app.artist !== ""; cursorShape: Qt.PointingHandCursor } TapHandler { enabled: side.app.artist !== ""; onTapped: side.window.openGroup("artist", side.app.artist) } }
        }
        Rectangle {
            id: tools
            anchors.right: parent.right; y: side.wide ? 6 : 10
            width: buttons.width + (side.wide ? 8 : 0); height: 32 + (side.wide ? 8 : 0); radius: 11
            color: side.wide ? "#8C0A0E12" : "transparent"
            Row { id: buttons; anchors.centerIn: parent
                IconButton { name: side.app.liked ? "heartf" : "heart"; on: side.app.liked; text: side.app.liked ? "Beğenmekten vazgeç  (L)" : "Beğen  (L)"; onClicked: side.app.toggleLike(side.app.songId) }
                IconButton { name: side.wide ? "shrink" : "open"; text: side.wide ? "Şarkıyı küçült  (F11)" : "Şarkıyı genişlet  (F11)"; onClicked: side.window.toggleWide() }
                IconButton { name: "more"; text: "Şarkının araçları"; onClicked: side.window.songMenu(side.app.songId, this) } }
        }
    }

    LyricsView {
        x: 24; width: side.width - 24 - 16
        y: side.top0 - 6; height: side.height - y - 44
        wide: side.wide
        head: side.head + 6
        Rectangle { width: parent.width; height: 28; gradient: Gradient { GradientStop { position: 0; color: Theme.songGround } GradientStop { position: 1; color: Qt.alpha(Theme.songGround, 0) } } }
        Rectangle { width: parent.width; height: 28; anchors.bottom: parent.bottom; gradient: Gradient { GradientStop { position: 0; color: Qt.alpha(Theme.songGround, 0) } GradientStop { position: 1; color: Theme.songGround } } }
    }

    Column {
        visible: !side.app.hasSong
        anchors.centerIn: parent; spacing: 12
        Icon { anchors.horizontalCenter: parent.horizontalCenter; name: "song"; size: 44; color: Theme.text3 }
        Text { text: "Soldan bir şarkı seç"; color: Theme.text2; font.pixelSize: 15 }
    }

    Text { x: 24; anchors.bottom: parent.bottom; anchors.bottomMargin: 14; text: side.app.format; color: Theme.text3; font.pixelSize: 12 }
    Row {
        anchors { right: parent.right; rightMargin: 20; bottom: parent.bottom; bottomMargin: 6 }
        spacing: 6
        IconButton { id: speaker; property real kept: 0.6; name: side.app.volume > 0 ? "vol" : "mute"; size: 18; text: side.app.volume > 0 ? "Sesi kapat" : "Sesi aç"; anchors.verticalCenter: parent.verticalCenter; onClicked: { if (side.app.volume > 0) { kept = side.app.volume; side.app.volume = 0 } else side.app.volume = kept } }
        Slide { width: side.wide ? 160 : 140; anchors.verticalCenter: parent.verticalCenter; value: side.app.volume; onMoved: side.app.volume = value; Accessible.name: "Ses düzeyi" }
    }
}
