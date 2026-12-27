#import <UIKit/UIKit.h>

NS_ASSUME_NONNULL_BEGIN

/**
 * In-process multi-touch injector for Non-Jailbroken iOS (.dylib injected into game IPA).
 * Dispatches independent UITouch / IOHIDEvent fingers (slots 0..3) directly into the host
 * game's UIWindow so physical fingers (left thumb joystick, right thumb trigger) are NEVER cancelled.
 */
@interface ROGTouchInjector : NSObject

+ (instancetype)shared;

- (void)touchDownAtSlot:(NSInteger)slot normalizedPoint:(CGPoint)normPt;
- (void)touchMoveAtSlot:(NSInteger)slot normalizedPoint:(CGPoint)normPt;
- (void)touchUpAtSlot:(NSInteger)slot;
- (void)flushAllSlots;

@end

NS_ASSUME_NONNULL_END
