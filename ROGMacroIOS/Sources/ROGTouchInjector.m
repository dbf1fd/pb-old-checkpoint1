#import "ROGTouchInjector.h"
#import <dlfcn.h>
#import <mach/mach_time.h>
#import <objc/message.h>

// Pure Native iOS UITouch + UITouchesEvent (sendEvent:) Multi-Touch Injector.
// ZERO JavaScript injected into WKWebView — goes straight through UIWindow -> WKContentView
// -> WebKit IPC so shootingpoint.xyz receives genuine event.isTrusted === true touch events.

typedef struct __IOHIDEvent *IOHIDEventRef;
typedef uint32_t IOHIDEventOptionBits;
typedef uint32_t IOHIDDigitizerTransducerType;

enum {
    kROGTransducerFinger = 2,
    kROGMaskRange = 1 << 0,
    kROGMaskTouch = 1 << 1,
    kROGMaskPosition = 1 << 2
};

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

static FnCreateDigitizerFingerEvent sCreateFinger = NULL;

static void ROGLoadIOKitOnce(void) {
    static dispatch_once_t onceToken;
    dispatch_once(&onceToken, ^{
        void *handle = dlopen("/System/Library/Frameworks/IOKit.framework/IOKit", RTLD_NOW);
        if (handle) {
            sCreateFinger = (FnCreateDigitizerFingerEvent)dlsym(handle, "IOHIDEventCreateDigitizerFingerEvent");
        }
    });
}

@interface UITouch (ROGPrivateTouch)
- (void)setWindow:(UIWindow *)window;
- (void)setView:(UIView *)view;
- (void)setTapCount:(NSUInteger)tapCount;
- (void)setIsTap:(BOOL)isTap;
- (void)setTimestamp:(NSTimeInterval)timestamp;
- (void)setPhase:(UITouchPhase)phase;
- (void)_setLocationInWindow:(CGPoint)location resetPrevious:(BOOL)resetPrevious;
- (void)_setIsFirstTouchForView:(BOOL)firstTouchForView;
- (void)_setHidEvent:(IOHIDEventRef)event;
@end

@interface UIEvent (ROGPrivateEvent)
- (void)_addTouch:(UITouch *)touch forDelayedDelivery:(BOOL)delayed;
- (void)_removeTouch:(UITouch *)touch;
- (void)_clearTouches;
- (void)_setHIDEvent:(IOHIDEventRef)event;
- (void)_setTimestamp:(NSTimeInterval)timestamp;
@end

@interface UIApplication (ROGPrivateEvent)
- (UIEvent *)_touchesEvent;
@end

@implementation ROGTouchInjector {
    UITouch *_slots[5];
    CGPoint _lastWinPt[5];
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
        for (int i = 0; i < 5; i++) {
            _slots[i] = nil;
            _lastWinPt[i] = CGPointZero;
        }
        ROGLoadIOKitOnce();
    }
    return self;
}

- (UIView *)findWebContentViewIn:(UIView *)root atPointInRoot:(CGPoint)pt {
    // Hit-test directly inside the WKWebView (bypassing our overlay) so the touch lands on WKContentView.
    UIView *hit = [root hitTest:pt withEvent:nil];
    if (hit) return hit;
    for (UIView *sub in root.subviews) {
        if ([NSStringFromClass(sub.class) containsString:@"WKContentView"]) return sub;
        UIView *deep = [self findWebContentViewIn:sub atPointInRoot:[sub convertPoint:pt fromView:root]];
        if (deep && [NSStringFromClass(deep.class) containsString:@"WKContentView"]) return deep;
    }
    return root;
}

- (IOHIDEventRef)createFingerHIDAt:(CGPoint)winPt slot:(NSInteger)slot phase:(UITouchPhase)phase {
    if (!sCreateFinger) return NULL;
    BOOL isTouch = (phase == UITouchPhaseBegan || phase == UITouchPhaseMoved || phase == UITouchPhaseStationary);
    uint32_t mask = (phase == UITouchPhaseMoved) ? kROGMaskPosition : (kROGMaskRange | kROGMaskTouch | kROGMaskPosition);
    uint32_t fid = (uint32_t)(10 + (slot % 5));
    return sCreateFinger(
        kCFAllocatorDefault,
        mach_absolute_time(),
        fid, fid,
        mask,
        winPt.x, winPt.y, 0.0,
        isTouch ? 1.0 : 0.0, 0.0,
        isTouch, isTouch,
        0
    );
}

- (void)dispatchSlot:(NSInteger)slot phase:(UITouchPhase)phase normPt:(CGPoint)normPt {
    NSInteger s = slot % 5;
    if (s < 0) s = 0;

    dispatch_async(dispatch_get_main_queue(), ^{
        WKWebView *wv = self.webView;
        UIWindow *win = wv.window;
        if (!wv || !win) return;

        UIApplication *app = UIApplication.sharedApplication;
        if (![app respondsToSelector:@selector(_touchesEvent)]) return;
        UIEvent *ev = [app _touchesEvent];
        if (!ev) return;

        CGRect wb = wv.bounds;
        CGPoint viewPt = CGPointMake(
            MAX(1.0, MIN(wb.size.width - 1.0, normPt.x * wb.size.width)),
            MAX(1.0, MIN(wb.size.height - 1.0, normPt.y * wb.size.height))
        );
        CGPoint winPt = (phase == UITouchPhaseEnded || phase == UITouchPhaseCancelled)
            ? self->_lastWinPt[s]
            : [wv convertPoint:viewPt toView:win];
        self->_lastWinPt[s] = winPt;

        NSTimeInterval now = NSProcessInfo.processInfo.systemUptime;
        UITouch *touch = self->_slots[s];

        if (phase == UITouchPhaseBegan) {
            UIView *targetView = [self findWebContentViewIn:wv atPointInRoot:viewPt];
            touch = [[UITouch alloc] init];
            if ([touch respondsToSelector:@selector(setWindow:)]) [touch setWindow:win];
            if ([touch respondsToSelector:@selector(setView:)]) [touch setView:targetView];
            if ([touch respondsToSelector:@selector(setTapCount:)]) [touch setTapCount:1];
            if ([touch respondsToSelector:@selector(setIsTap:)]) [touch setIsTap:YES];
            if ([touch respondsToSelector:@selector(_setIsFirstTouchForView:)]) [touch _setIsFirstTouchForView:YES];
            if ([touch respondsToSelector:@selector(_setLocationInWindow:resetPrevious:)]) {
                [touch _setLocationInWindow:winPt resetPrevious:YES];
            }
            if ([touch respondsToSelector:@selector(setPhase:)]) [touch setPhase:UITouchPhaseBegan];
            if ([touch respondsToSelector:@selector(setTimestamp:)]) [touch setTimestamp:now];
            self->_slots[s] = touch;
        } else {
            if (!touch) return;
            if ([touch respondsToSelector:@selector(_setLocationInWindow:resetPrevious:)]) {
                [touch _setLocationInWindow:winPt resetPrevious:NO];
            }
            if ([touch respondsToSelector:@selector(setPhase:)]) [touch setPhase:phase];
            if ([touch respondsToSelector:@selector(setTimestamp:)]) [touch setTimestamp:now];
        }

        IOHIDEventRef hid = [self createFingerHIDAt:winPt slot:s phase:phase];
        if (hid && [touch respondsToSelector:@selector(_setHidEvent:)]) {
            [touch _setHidEvent:hid];
        }

        // CRITICAL: NEVER call [ev _clearTouches] — that wipes out the user's real physical
        // fingers (left walking joystick / right aim finger) from UIKit's shared _touchesEvent!
        // Instead, keep all existing real touches intact and only add/update our own macro touches.
        if ([ev respondsToSelector:@selector(_setTimestamp:)]) [ev _setTimestamp:now];

        NSSet<UITouch *> *existing = ev.allTouches;
        for (int i = 0; i < 5; i++) {
            UITouch *t = self->_slots[i];
            if (!t) continue;
            if (i != (int)s && [t respondsToSelector:@selector(setPhase:)]) {
                [t setPhase:UITouchPhaseStationary];
                if ([t respondsToSelector:@selector(setTimestamp:)]) [t setTimestamp:now];
            }
            if (![existing containsObject:t] && [ev respondsToSelector:@selector(_addTouch:forDelayedDelivery:)]) {
                [ev _addTouch:t forDelayedDelivery:NO];
            }
        }

        [app sendEvent:ev];

        if (phase == UITouchPhaseEnded || phase == UITouchPhaseCancelled) {
            if ([ev respondsToSelector:@selector(_removeTouch:)]) {
                [ev _removeTouch:touch];
            }
            self->_slots[s] = nil;
        }
        if (hid) CFRelease(hid);
    });
}

- (void)touchDownAtSlot:(NSInteger)slot normalizedPoint:(CGPoint)normPt {
    [self dispatchSlot:slot phase:UITouchPhaseBegan normPt:normPt];
}

- (void)touchMoveAtSlot:(NSInteger)slot normalizedPoint:(CGPoint)normPt {
    [self dispatchSlot:slot phase:UITouchPhaseMoved normPt:normPt];
}

- (void)touchUpAtSlot:(NSInteger)slot {
    [self dispatchSlot:slot phase:UITouchPhaseEnded normPt:CGPointMake(0.5, 0.5)];
}

- (void)flushAllSlots {
    for (int i = 0; i < 5; i++) {
        [self dispatchSlot:i phase:UITouchPhaseCancelled normPt:CGPointMake(0.5, 0.5)];
    }
}

@end
