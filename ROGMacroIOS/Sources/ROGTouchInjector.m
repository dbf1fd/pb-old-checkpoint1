#import "ROGTouchInjector.h"
#import <dlfcn.h>
#import <mach/mach_time.h>

// Pure Native iOS IOHIDEvent Multi-Touch Injector (ZERO JavaScript injected into WKWebView).
// Delivers genuine UIKit/WebKit hardware digitizer events so the game receives event.isTrusted === true.

typedef struct __IOHIDEvent *IOHIDEventRef;
typedef uint32_t IOHIDEventOptionBits;
typedef uint32_t IOHIDDigitizerTransducerType;
typedef uint32_t IOHIDEventField;

enum {
    kROGTransducerHand = 3,
    kROGTransducerFinger = 2,
    kROGMaskRange = 1 << 0,
    kROGMaskTouch = 1 << 1,
    kROGMaskPosition = 1 << 2,
    kROGFieldDigitizerIsDisplayIntegrated = (11 << 16) | 25
};

typedef IOHIDEventRef (*FnCreateDigitizerEvent)(
    CFAllocatorRef allocator,
    uint64_t timeStamp,
    IOHIDDigitizerTransducerType type,
    uint32_t index,
    uint32_t identity,
    uint32_t eventMask,
    uint32_t buttonMask,
    double x, double y, double z,
    double tipPressure, double barrelPressure,
    Boolean range, Boolean touch,
    IOHIDEventOptionBits options
);

typedef IOHIDEventRef (*FnCreateDigitizerFingerEvent)(
    CFAllocatorRef allocator,
    uint64_t timeStamp,
    uint32_t index,
    uint32_t identity,
    uint32_t eventMask,
    double x, double y, double z,
    double tipPressure, double twist,
    Boolean range, Boolean touch,
    IOHIDEventOptionBits options
);

typedef void (*FnAppendEvent)(IOHIDEventRef parent, IOHIDEventRef child, IOHIDEventOptionBits options);
typedef void (*FnSetIntegerValue)(IOHIDEventRef event, IOHIDEventField field, CFIndex value);
typedef void (*FnSetSenderID)(IOHIDEventRef event, uint64_t senderID);

static FnCreateDigitizerEvent sCreateDigitizer = NULL;
static FnCreateDigitizerFingerEvent sCreateFinger = NULL;
static FnAppendEvent sAppendEvent = NULL;
static FnSetIntegerValue sSetIntVal = NULL;
static FnSetSenderID sSetSenderID = NULL;
static BOOL sIOKitLoaded = NO;

static void ROGLoadIOKitOnce(void) {
    static dispatch_once_t onceToken;
    dispatch_once(&onceToken, ^{
        void *handle = dlopen("/System/Library/Frameworks/IOKit.framework/IOKit", RTLD_NOW);
        if (!handle) return;
        sCreateDigitizer = (FnCreateDigitizerEvent)dlsym(handle, "IOHIDEventCreateDigitizerEvent");
        sCreateFinger = (FnCreateDigitizerFingerEvent)dlsym(handle, "IOHIDEventCreateDigitizerFingerEvent");
        sAppendEvent = (FnAppendEvent)dlsym(handle, "IOHIDEventAppendEvent");
        sSetIntVal = (FnSetIntegerValue)dlsym(handle, "IOHIDEventSetIntegerValue");
        sSetSenderID = (FnSetSenderID)dlsym(handle, "IOHIDEventSetSenderID");
        sIOKitLoaded = (sCreateDigitizer && sCreateFinger && sAppendEvent);
    });
}

@interface UIApplication (ROGPrivateHID)
- (void)_enqueueHIDEvent:(IOHIDEventRef)event;
@end

typedef struct {
    BOOL active;
    CGPoint normPt;
} ROGFingerSlot;

@implementation ROGTouchInjector {
    ROGFingerSlot _slots[4];
}

+ (instancetype)shared {
    static ROGTouchInjector *inst;
    static dispatch_once_t onceToken;
    dispatch_once(&onceToken, ^{ inst = [[ROGTouchInjector alloc] init]; });
    return inst;
}

- (instancetype)init {
    self = [super init];
    if (self) {
        memset(_slots, 0, sizeof(_slots));
        ROGLoadIOKitOnce();
    }
    return self;
}

// Convert normalized portrait/landscape view coordinates (0..1) into IOHID normalized
// native portrait screen coordinates (0..1) expected by UIApplication._enqueueHIDEvent:.
- (CGPoint)hidNormalizedPointFromViewNorm:(CGPoint)pt {
    CGFloat nx = MAX(0.005, MIN(0.995, pt.x));
    CGFloat ny = MAX(0.005, MIN(0.995, pt.y));

    UIInterfaceOrientation ori = UIInterfaceOrientationPortrait;
    if (@available(iOS 13.0, *)) {
        UIWindowScene *ws = self.webView.window.windowScene;
        if (ws) ori = ws.interfaceOrientation;
    }
    switch (ori) {
        case UIInterfaceOrientationLandscapeRight:
            // Home/indicator on right -> portrait X = 1 - ny, portrait Y = nx
            return CGPointMake(1.0 - ny, nx);
        case UIInterfaceOrientationLandscapeLeft:
            // Home/indicator on left -> portrait X = ny, portrait Y = 1 - nx
            return CGPointMake(ny, 1.0 - nx);
        case UIInterfaceOrientationPortraitUpsideDown:
            return CGPointMake(1.0 - nx, 1.0 - ny);
        default:
            return CGPointMake(nx, ny);
    }
}

- (void)dispatchSlot:(NSInteger)slot phase:(NSInteger)phase normPt:(CGPoint)pt {
    // phase: 0 = down, 1 = move, 2 = up
    NSInteger s = slot % 4;
    if (s < 0) s = 0;

    dispatch_async(dispatch_get_main_queue(), ^{
        if (!sIOKitLoaded) return;
        UIApplication *app = UIApplication.sharedApplication;
        SEL enqSel = NSSelectorFromString(@"_enqueueHIDEvent:");
        if (![app respondsToSelector:enqSel]) return;

        if (phase == 0) {
            self->_slots[s].active = YES;
            self->_slots[s].normPt = pt;
        } else if (phase == 1) {
            if (!self->_slots[s].active) return;
            self->_slots[s].normPt = pt;
        } else {
            if (!self->_slots[s].active) return;
            self->_slots[s].active = NO;
        }

        uint64_t ts = mach_absolute_time();
        BOOL anyActive = NO;
        CGPoint leadPt = [self hidNormalizedPointFromViewNorm:self->_slots[s].normPt];
        for (int i = 0; i < 4; i++) {
            if (self->_slots[i].active) { anyActive = YES; break; }
        }

        uint32_t parentMask = (phase == 1) ? kROGMaskPosition : (kROGMaskRange | kROGMaskTouch | kROGMaskPosition);
        IOHIDEventRef parent = sCreateDigitizer(
            kCFAllocatorDefault,
            ts,
            kROGTransducerHand,
            0, 0,
            parentMask,
            0,
            leadPt.x, leadPt.y, 0.0,
            0.0, 0.0,
            anyActive, anyActive,
            0
        );
        if (!parent) return;
        if (sSetIntVal) sSetIntVal(parent, kROGFieldDigitizerIsDisplayIntegrated, 1);
        if (sSetSenderID) sSetSenderID(parent, 0x8000000817319375ULL);

        for (int i = 0; i < 4; i++) {
            BOOL isChanged = (i == (int)s);
            BOOL isTouch = self->_slots[i].active;
            if (!isTouch && !isChanged) continue;

            CGPoint hp = [self hidNormalizedPointFromViewNorm:self->_slots[i].normPt];
            uint32_t fMask = 0;
            if (isChanged) {
                fMask = (phase == 1) ? kROGMaskPosition : (kROGMaskRange | kROGMaskTouch | kROGMaskPosition);
            } else {
                fMask = kROGMaskPosition;
            }
            // Finger IDs 10..13 avoid colliding with user's physical fingers (1..5)
            uint32_t fingerId = (uint32_t)(10 + i);
            IOHIDEventRef child = sCreateFinger(
                kCFAllocatorDefault,
                ts,
                fingerId,
                fingerId,
                fMask,
                hp.x, hp.y, 0.0,
                isTouch ? 1.0 : 0.0,
                0.0,
                isTouch,
                isTouch,
                0
            );
            if (child) {
                sAppendEvent(parent, child, 0);
                CFRelease(child);
            }
        }

        [app _enqueueHIDEvent:parent];
        CFRelease(parent);
    });
}

- (void)touchDownAtSlot:(NSInteger)slot normalizedPoint:(CGPoint)normPt {
    [self dispatchSlot:slot phase:0 normPt:normPt];
}

- (void)touchMoveAtSlot:(NSInteger)slot normalizedPoint:(CGPoint)normPt {
    [self dispatchSlot:slot phase:1 normPt:normPt];
}

- (void)touchUpAtSlot:(NSInteger)slot {
    NSInteger s = slot % 4;
    if (s < 0) s = 0;
    [self dispatchSlot:s phase:2 normPt:_slots[s].normPt];
}

- (void)flushAllSlots {
    for (int i = 0; i < 4; i++) {
        [self dispatchSlot:i phase:2 normPt:_slots[i].normPt];
    }
}

@end
