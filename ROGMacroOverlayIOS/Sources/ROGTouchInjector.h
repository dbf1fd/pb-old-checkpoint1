#import <UIKit/UIKit.h>
#import <WebKit/WebKit.h>

NS_ASSUME_NONNULL_BEGIN

/**
 * Multi-touch injector for standalone WKWebView iOS IPA (ROGMacroOverlayIOS.ipa).
 * Uses 100% public WebKit JS TouchEvent + PointerEvent synthesis (virtual pointer IDs 100..103)
 * so physical left-thumb joystick and right-thumb trigger are NEVER cancelled on iOS 15–19+.
 */
@interface ROGTouchInjector : NSObject
@property (nonatomic, weak, nullable) WKWebView *webView;

+ (instancetype)shared;

- (void)touchDownAtSlot:(NSInteger)slot normalizedPoint:(CGPoint)normPt;
- (void)touchMoveAtSlot:(NSInteger)slot normalizedPoint:(CGPoint)normPt;
- (void)touchUpAtSlot:(NSInteger)slot;
- (void)flushAllSlots;

@end

NS_ASSUME_NONNULL_END
