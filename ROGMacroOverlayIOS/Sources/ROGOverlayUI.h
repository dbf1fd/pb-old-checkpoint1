#import <UIKit/UIKit.h>

NS_ASSUME_NONNULL_BEGIN

@interface ROGOverlayUI : NSObject
+ (instancetype)shared;
- (void)show;
- (void)hideAll;
@end

NS_ASSUME_NONNULL_END
