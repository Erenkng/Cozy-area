cmake_minimum_required(VERSION 3.24)
file(READ "${CMAKE_CURRENT_SOURCE_DIR}/SURUM" MUZIK_VERSION)
string(STRIP "${MUZIK_VERSION}" MUZIK_VERSION)
project(Muzik VERSION ${MUZIK_VERSION} LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 20)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_EXTENSIONS OFF)
if(NOT CMAKE_BUILD_TYPE AND NOT CMAKE_CONFIGURATION_TYPES)
  set(CMAKE_BUILD_TYPE Release)
endif()

find_package(Qt6 6.8 REQUIRED COMPONENTS Core Gui Network Qml Quick QuickControls2 Multimedia Sql Svg Concurrent Test)
qt_standard_project_setup(REQUIRES 6.8)

# FFmpeg: FFMPEG_ROOT içinde include ve lib (BtbN'in paylaşımlı LGPL derlemesi ya da sistemdeki).
set(FFMPEG_ROOT "" CACHE PATH "FFmpeg klasörü")
find_path(FFMPEG_INCLUDE libavformat/avformat.h HINTS "${FFMPEG_ROOT}/include" REQUIRED)
foreach(lib avformat avcodec avutil swresample)
  find_library(FFMPEG_${lib} ${lib} HINTS "${FFMPEG_ROOT}/lib" REQUIRED)
  list(APPEND FFMPEG_LIBS ${FFMPEG_${lib}})
endforeach()

# Arayüzü bilmeyen kısım; denemeler de bunu kullanır.
qt_add_library(core STATIC
  src/Media.h src/Media.cpp src/Lyrics.h src/Lyrics.cpp src/Queue.h src/Queue.cpp src/Text.h src/Text.cpp
  src/Peaks.h src/Peaks.cpp src/Library.h src/Library.cpp src/Tone.h src/Tone.cpp src/Engine.h src/Engine.cpp
  src/Sync.h src/Sync.cpp src/Secure.h src/Secure.cpp src/Link.h src/Link.cpp
  src/Shelf.h src/Shelf.cpp src/Pretend.h src/Pretend.cpp)
target_include_directories(core PUBLIC src ${FFMPEG_INCLUDE})
target_link_libraries(core PUBLIC Qt6::Core Qt6::Network Qt6::Gui Qt6::Sql Qt6::Multimedia Qt6::Concurrent ${FFMPEG_LIBS})
# Şifreleme: Windows'ta kendi kitaplığı, denemede OpenSSL.
if(WIN32)
  target_link_libraries(core PUBLIC bcrypt crypt32)
else()
  find_package(OpenSSL REQUIRED COMPONENTS Crypto)
  target_link_libraries(core PUBLIC OpenSSL::Crypto)
endif()
if(MSVC)
  target_compile_options(core PUBLIC /utf-8 /W3 /permissive-)
  target_compile_definitions(core PUBLIC _USE_MATH_DEFINES NOMINMAX WIN32_LEAN_AND_MEAN)
else()
  target_compile_options(core PUBLIC -Wall -Wextra)
endif()

qt_add_executable(Muzik src/main.cpp src/App.h src/App.cpp src/Models.h src/Models.cpp src/Wave.h src/Wave.cpp src/Icons.h src/Icons.cpp src/Frame.h src/Frame.cpp src/Check.h src/Check.cpp)
set_target_properties(Muzik PROPERTIES WIN32_EXECUTABLE ON RUNTIME_OUTPUT_DIRECTORY "${CMAKE_BINARY_DIR}/bin")
if(WIN32)
  target_sources(Muzik PRIVATE kurulum/muzik.rc)
  target_link_libraries(Muzik PRIVATE dwmapi user32)
endif()
target_compile_definitions(Muzik PRIVATE MUZIK_VERSION="${MUZIK_VERSION}")
set_source_files_properties(src/simgeler.txt PROPERTIES QT_RESOURCE_ALIAS simgeler.txt)
set(FONTS ../app/src/main/res/font/outfit_regular.ttf ../app/src/main/res/font/outfit_semibold.ttf ../app/src/main/res/font/outfit_bold.ttf ../app/src/main/res/font/outfit_extrabold.ttf)
foreach(font ${FONTS})
  get_filename_component(name ${font} NAME)
  set_source_files_properties(${font} PROPERTIES QT_RESOURCE_ALIAS yazi/${name})
endforeach()
set_source_files_properties(qml/Theme.qml PROPERTIES QT_QML_SINGLETON_TYPE TRUE)
qt_add_qml_module(Muzik URI Muzik VERSION 1.0
  QML_FILES qml/Main.qml qml/Theme.qml qml/Icon.qml qml/IconButton.qml qml/PlayButton.qml qml/PillButton.qml qml/Tab.qml qml/FindField.qml qml/Slide.qml qml/Tip.qml
    qml/Spine.qml qml/SongSide.qml qml/LyricsView.qml qml/LibrarySide.qml qml/SongTable.qml qml/GroupGrid.qml qml/QueueList.qml qml/FoldersPage.qml qml/Cover.qml qml/Menu2.qml qml/MenuRow.qml qml/Avatar.qml qml/Sheet.qml qml/ListPick.qml qml/PhonePage.qml qml/SelectionBar.qml qml/CaptionButtons.qml qml/Toast.qml
  RESOURCES ${FONTS} src/simgeler.txt)
target_link_libraries(Muzik PRIVATE core Qt6::Network Qt6::Quick Qt6::Qml Qt6::QuickControls2 Qt6::Svg)

enable_testing()
qt_add_executable(denemeler tests/tests.cpp)
target_link_libraries(denemeler PRIVATE core Qt6::Test)
add_test(NAME denemeler COMMAND denemeler)

install(TARGETS Muzik RUNTIME DESTINATION .)
