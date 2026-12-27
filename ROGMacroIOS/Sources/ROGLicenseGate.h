#import <UIKit/UIKit.h>

NS_ASSUME_NONNULL_BEGIN

@interface ROGLicenseGate : NSObject
+ (instancetype)shared;
- (BOOL)isLicensed;
- (NSString *)savedKey;
- (void)startHeartbeatWithLostHandler:(void (^)(NSString *reason))onLost;
- (void)activateWithKey:(NSString *)rawKey completion:(void (^)(BOOL ok, NSString *message))completion;
- (void)showActivationPromptWithMessage:(nullable NSString *)msg onActivated:(void (^)(void))onActivated;
@end

NS_ASSUME_NONNULL_END
