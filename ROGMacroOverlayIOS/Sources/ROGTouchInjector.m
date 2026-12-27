#import "ROGTouchInjector.h"
#import <objc/message.h>
#import <dlfcn.h>
#import <mach/mach_time.h>

// Dynamically resolved IOHIDEvent C symbols (avoids linking private IOKit headers at build time)
typedef void *IOHIDEventRef;
typedef IOHIDEventRef (*IOHIDEventCreateDigitizerEventFn)(
    CFAllocatorRef allocator, uint64_t timeStamp, uint32_t transducer,
    uint32_t index, uint32_t identity, uint32_t eventMask, uint32_t buttonMask,
    double x, double y, double z, double tipPressure, double twist,
    Boolean range, Boolean touch, uint32_t options);
typedef IOHIDEventRef (*IOHIDEventCreateDigitizerFingerEventFn)(
    CFAllocatorRef allocator, uint64_t timeStamp, uint32_t index, uint32_t identity,
    uint32_t eventMask, double x, double y, double z, double tipPressure, double twist,
    Boolean range, Boolean touch, uint32_t options);
typedef void (*IOHIDEventAppendEventFn)(IOHIDEventRef parent, IOHIDEventRef child, uint32_t options);

@interface UITouch (ROGPrivate)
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

@interface UIEvent (ROGPrivate)
- (void)_addTouch:(UITouch *)touch forDelayedDelivery:(BOOL)delayed;
- (void)_clearTouches;
- (void)_setTimestamp:(NSTimeInterval)timestamp;
- (void)_setHIDEvent:(IOHIDEventRef)event;
@end

@interface UIApplication (ROGPrivate)
- (UIEvent *)_touchesEvent;
@end

static const NSInteger kMaxVirtualSlots = 4;

@implementation ROGTouchInjector {
    NSMutableDictionary<NSNumber *, UITouch *> *_activeTouches;
    IOHIDEventCreateDigitizerEventFn _createDigitizer;
    IOHIDEventCreateDigitizerFingerEventFn _createFinger;
    IOHIDEventAppendEventFn _appendEvent;
}

+ (instancetype)shared {
    static ROGTouchInjector *inst;
    static dispatch_once_t onceToken;
    dispatch_once(&onceToken, ^{
        inst = [[ROGTouchInjector alloc] init];
    });
    return inst;
}

- (instancetype)init {
    self = [super init];
    if (self) {
        _activeTouches = [NSMutableDictionary dictionary];
        _createDigitizer = (IOHIDEventCreateDigitizerEventFn)dlsym(RTLD_DEFAULT, "IOHIDEventCreateDigitizerEvent");
        _createFinger = (IOHIDEventCreateDigitizerFingerEventFn)dlsym(RTLD_DEFAULT, "IOHIDEventCreateDigitizerFingerEvent");
        _appendEvent = (IOHIDEventAppendEventFn)dlsym(RTLD_DEFAULT, "IOHIDEventAppendEvent");
    }
    return self;
}

- (UIWindow *)hostGameWindow {
    UIApplication *app = UIApplication.sharedApplication;
    if (!app) return nil;
    NSMutableArray<UIWindow *> *candidates = [NSMutableArray array];
    if (@available(iOS 13.0, *)) {
        for (UIScene *scene in app.connectedScenes) {
            if ([scene isKindOfClass:[UIWindowScene class]]) {
                UIWindowScene *ws = (UIWindowScene *)scene;
                for (UIWindow *w in ws.windows) {
                    if (!w.hidden && w.alpha > 0.01 && ![NSStringFromClass(w.class) hasPrefix:@"ROG"]) {
                        [candidates addObject:w];
                    }
                }
            }
        }
    }
    if (candidates.count == 0) {
#pragma clang diagnostic push
#pragma clang diagnostic ignored "-Wdeprecated-declarations"
        for (UIWindow *w in app.windows) {
            if (!w.hidden && w.alpha > 0.01 && ![NSStringFromClass(w.class) hasPrefix:@"ROG"]) {
                [candidates addObject:w];
            }
        }
#pragma clang diagnostic pop
    }
    // Prefer normal-level key game window
    UIWindow *best = candidates.firstObject;
    for (UIWindow *w in candidates) {
        if (w.windowLevel == UIWindowLevelNormal) {
            best = w;
            if (w.isKeyWindow) break;
        }
    }
    return best;
}

- (IOHIDEventRef)createHidEventForSlot:(NSInteger)slot point:(CGPoint)pt inWindow:(UIWindow *)win isTouch:(BOOL)isTouch isMove:(BOOL)isMove {
    if (!_createDigitizer || !_createFinger || !_appendEvent || !win) return NULL;
    uint64_t ts = mach_absolute_time();
    CGSize sz = win.bounds.size;
    double nx = sz.width > 1.0 ? (pt.x / sz.width) : 0.5;
    double ny = sz.height > 1.0 ? (pt.y / sz.height) : 0.5;
    uint32_t fingerId = (uint32_t)(12 + (slot % kMaxVirtualSlots));
    uint32_t mask = isMove ? 4 /* position */ : (isTouch ? (1 | 2) /* range+touch */ : 2);

    IOHIDEventRef parent = _createDigitizer(kCFAllocatorDefault, ts, 3 /* hand */,
        0, 0, mask, isTouch ? 1 : 0, nx, ny, 0.0, 0.0, 0.0, isTouch, isTouch, 0);
    if (!parent) return NULL;
    IOHIDEventRef child = _createFinger(kCFAllocatorDefault, ts, fingerId, fingerId,
        mask, nx, ny, 0.0, isTouch ? 1.0 : 0.0, 0.0, isTouch, isTouch, 0);
    if (child) {
        _appendEvent(parent, child, 0);
        CFRelease(child);
    }
    return parent;
}

- (void)dispatchTouchesEventWithHID:(IOHIDEventRef)hidEvent {
    UIApplication *app = UIApplication.sharedApplication;
    if (!app || ![app respondsToSelector:@selector(_touchesEvent)]) return;
    UIEvent *ev = [app _touchesEvent];
    if (!ev) return;

    NSTimeInterval now = NSProcessInfo.processInfo.systemUptime;
    if ([ev respondsToSelector:@selector(_clearTouches)]) {
        [ev _clearTouches];
    }
    if ([ev respondsToSelector:@selector(_setTimestamp:)]) {
        [ev _setTimestamp:now];
    }
    if (hidEvent && [ev respondsToSelector:@selector(_setHIDEvent:)]) {
        [ev _setHIDEvent:hidEvent];
    }

    for (UITouch *t in _activeTouches.allValues) {
        if ([ev respondsToSelector:@selector(_addTouch:forDelayedDelivery:)]) {
            [ev _addTouch:t forDelayedDelivery:NO];
        }
    }
    [app sendEvent:ev];
}

- (void)touchDownAtSlot:(NSInteger)slot normalizedPoint:(CGPoint)normPt {
    NSInteger s = slot % kMaxVirtualSlots;
    dispatch_async(dispatch_get_main_queue(), ^{
        UIWindow *win = [self hostGameWindow];
        if (!win) return;

        CGPoint pt = CGPointMake(
            MAX(2.0, MIN(win.bounds.size.width - 2.0, normPt.x * win.bounds.size.width)),
            MAX(2.0, MIN(win.bounds.size.height - 2.0, normPt.y * win.bounds.size.height))
        );
        UIView *hitView = [win hitTest:pt withEvent:nil] ?: win;

        UITouch *touch = [[UITouch alloc] init];
        NSTimeInterval now = NSProcessInfo.processInfo.systemUptime;
        if ([touch respondsToSelector:@selector(setWindow:)]) [touch setWindow:win];
        if ([touch respondsToSelector:@selector(setView:)]) [touch setView:hitView];
        if ([touch respondsToSelector:@selector(setTapCount:)]) [touch setTapCount:1];
        if ([touch respondsToSelector:@selector(setIsTap:)]) [touch setIsTap:YES];
        if ([touch respondsToSelector:@selector(setTimestamp:)]) [touch setTimestamp:now];
        if ([touch respondsToSelector:@selector(_setLocationInWindow:resetPrevious:)]) {
            [touch _setLocationInWindow:pt resetPrevious:YES];
        }
        if ([touch respondsToSelector:@selector(_setIsFirstTouchForView:)]) {
            [touch _setIsFirstTouchForView:YES];
        }
        if ([touch respondsToSelector:@selector(setPhase:)]) [touch setPhase:UITouchPhaseBegan];

        IOHIDEventRef hid = [self createHidEventForSlot:s point:pt inWindow:win isTouch:YES isMove:NO];
        if (hid && [touch respondsToSelector:@selector(_setHidEvent:)]) {
            [touch _setHidEvent:hid];
        }

        // Keep other active touches stationary while this slot begins
        for (NSNumber *k in self->_activeTouches) {
            UITouch *other = self->_activeTouches[k];
            if (other.phase == UITouchPhaseBegan && [other respondsToSelector:@selector(setPhase:)]) {
                [other setPhase:UITouchPhaseStationary];
            }
        }
        self->_activeTouches[@(s)] = touch;
        [self dispatchTouchesEventWithHID:hid];
        if (hid) CFRelease(hid);
    });
}

- (void)touchMoveAtSlot:(NSInteger)slot normalizedPoint:(CGPoint)normPt {
    NSInteger s = slot % kMaxVirtualSlots;
    dispatch_async(dispatch_get_main_queue(), ^{
        UITouch *touch = self->_activeTouches[@(s)];
        UIWindow *win = touch.window ?: [self hostGameWindow];
        if (!touch || !win) return;

        CGPoint pt = CGPointMake(
            MAX(2.0, MIN(win.bounds.size.width - 2.0, normPt.x * win.bounds.size.width)),
            MAX(2.0, MIN(win.bounds.size.height - 2.0, normPt.y * win.bounds.size.height))
        );
        NSTimeInterval now = NSProcessInfo.processInfo.systemUptime;
        if ([touch respondsToSelector:@selector(setTimestamp:)]) [touch setTimestamp:now];
        if ([touch respondsToSelector:@selector(_setLocationInWindow:resetPrevious:)]) {
            [touch _setLocationInWindow:pt resetPrevious:NO];
        }
        if ([touch respondsToSelector:@selector(setPhase:)]) [touch setPhase:UITouchPhaseMoved];

        IOHIDEventRef hid = [self createHidEventForSlot:s point:pt inWindow:win isTouch:YES isMove:YES];
        if (hid && [touch respondsToSelector:@selector(_setHidEvent:)]) {
            [touch _setHidEvent:hid];
        }
        [self dispatchTouchesEventWithHID:hid];
        if (hid) CFRelease(hid);
    });
}

- (void)touchUpAtSlot:(NSInteger)slot {
    NSInteger s = slot % kMaxVirtualSlots;
    dispatch_async(dispatch_get_main_queue(), ^{
        UITouch *touch = self->_activeTouches[@(s)];
        if (!touch) return;
        UIWindow *win = touch.window ?: [self hostGameWindow];
        CGPoint pt = [touch locationInView:win];
        NSTimeInterval now = NSProcessInfo.processInfo.systemUptime;
        if ([touch respondsToSelector:@selector(setTimestamp:)]) [touch setTimestamp:now];
        if ([touch respondsToSelector:@selector(setPhase:)]) [touch setPhase:UITouchPhaseEnded];

        IOHIDEventRef hid = [self createHidEventForSlot:s point:pt inWindow:win isTouch:NO isMove:NO];
        if (hid && [touch respondsToSelector:@selector(_setHidEvent:)]) {
            [touch _setHidEvent:hid];
        }
        [self dispatchTouchesEventWithHID:hid];
        [self->_activeTouches removeObjectForKey:@(s)];
        if (hid) CFRelease(hid);
    });
}

- (void)flushAllSlots {
    dispatch_async(dispatch_get_main_queue(), ^{
        if (self->_activeTouches.count == 0) return;
        NSTimeInterval now = NSProcessInfo.processInfo.systemUptime;
        for (UITouch *touch in self->_activeTouches.allValues) {
            if ([touch respondsToSelector:@selector(setTimestamp:)]) [touch setTimestamp:now];
            if ([touch respondsToSelector:@selector(setPhase:)]) [touch setPhase:UITouchPhaseEnded];
        }
        [self dispatchTouchesEventWithHID:NULL];
        [self->_activeTouches removeAllObjects];
    });
}

@end
