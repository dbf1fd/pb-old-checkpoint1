SDK := $(shell xcrun --sdk iphoneos --show-sdk-path)
CC := $(shell xcrun --sdk iphoneos --find clang)
TARGET := build/ROGMacroOverlay.dylib
SRCS := $(wildcard Sources/*.m)

CFLAGS := -arch arm64 \
          -isysroot $(SDK) \
          -miphoneos-version-min=14.0 \
          -fobjc-arc \
          -fmodules \
          -O2 \
          -Wall \
          -Wno-deprecated-declarations

LDFLAGS := -dynamiclib \
           -install_name @executable_path/Frameworks/ROGMacroOverlay.dylib \
           -framework UIKit \
           -framework Foundation \
           -framework QuartzCore \
           -framework CoreGraphics

all: $(TARGET)

$(TARGET): $(SRCS)
	@mkdir -p build
	$(CC) $(CFLAGS) $(LDFLAGS) $(SRCS) -o $(TARGET)
	@echo "Built $(TARGET)"
	@file $(TARGET)
	@shasum -a 256 $(TARGET)

clean:
	rm -rf build

.PHONY: all clean
