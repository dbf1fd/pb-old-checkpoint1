#import <UIKit/UIKit.h>

NS_ASSUME_NONNULL_BEGIN

@interface ROGLicenseGate : NSObject
@property (nonatomic, copy, readonly, nullable) NSString *liveStudioHtml;
@property (nonatomic, copy, readonly, nullable) NSString *liveTouchBridgeJs;
@property (nonatomic, strong, readonly, nullable) NSArray<NSDictionary *> *liveDefaultProfiles;
@property (nonatomic, copy, readonly) NSString *activeGameKey;
@property (nonatomic, copy, readonly) NSString *activeGameUrl;
@property (nonatomic, strong, readonly) NSArray<NSDictionary *> *availableGames;
+ (instancetype)shared;
- (BOOL)isLicensed;
- (NSString *)savedKey;
- (void)clearLivePayload;
- (void)selectGameWithKey:(NSString *)gameKey url:(NSString *)gameUrl;
- (void)startHeartbeatWithLostHandler:(void (^)(NSString *reason))onLost;
- (void)activateWithKey:(NSString *)rawKey completion:(void (^)(BOOL ok, NSString *message))completion;
- (void)showActivationPromptWithMessage:(nullable NSString *)msg onActivated:(void (^)(void))onActivated;
@end

NS_ASSUME_NONNULL_END
