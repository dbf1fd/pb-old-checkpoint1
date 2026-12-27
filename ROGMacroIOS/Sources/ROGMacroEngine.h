#import <Foundation/Foundation.h>
#import "ROGProfileModel.h"

NS_ASSUME_NONNULL_BEGIN

@interface ROGMacroEngine : NSObject
@property (nonatomic, copy, nullable) void (^onActiveChanged)(NSString * _Nullable activeProfileId);
@property (nonatomic, readonly, nullable) NSString *runningProfileId;

+ (instancetype)shared;
- (void)startProfile:(ROGTriggerProfile *)profile;
- (void)stopAll;
@end

NS_ASSUME_NONNULL_END
