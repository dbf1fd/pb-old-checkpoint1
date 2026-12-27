#import <UIKit/UIKit.h>
#import <WebKit/WebKit.h>

NS_ASSUME_NONNULL_BEGIN

@interface ROGTouchInjector : NSObject
@property (nonatomic, weak, nullable) WKWebView *webView;

+ (instancetype)shared;
- (void)touchDownAtSlot:(NSInteger)slot normalizedPoint:(CGPoint)normPt;
- (void)touchMoveAtSlot:(NSInteger)slot normalizedPoint:(CGPoint)normPt;
- (void)touchUpAtSlot:(NSInteger)slot;
- (void)flushAllSlots;
@end

NS_ASSUME_NONNULL_END
