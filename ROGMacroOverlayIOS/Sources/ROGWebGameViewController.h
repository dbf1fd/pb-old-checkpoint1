#import <UIKit/UIKit.h>
#import <WebKit/WebKit.h>

NS_ASSUME_NONNULL_BEGIN

@interface ROGWebGameViewController : UIViewController <WKNavigationDelegate, WKUIDelegate>
+ (nullable instancetype)shared;
- (void)loadGameURLString:(NSString *)urlStr;
- (void)reloadGame;
- (void)presentGameUrlPicker;
@end

NS_ASSUME_NONNULL_END
