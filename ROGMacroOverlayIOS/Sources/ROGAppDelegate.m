#import "ROGAppDelegate.h"
#import "ROGWebGameViewController.h"

@implementation ROGAppDelegate

- (BOOL)application:(UIApplication *)application didFinishLaunchingWithOptions:(NSDictionary *)launchOptions {
    self.window = [[UIWindow alloc] initWithFrame:UIScreen.mainScreen.bounds];
    self.window.backgroundColor = [UIColor colorWithRed:0.03 green:0.02 blue:0.05 alpha:1.0];
    self.window.rootViewController = [[ROGWebGameViewController alloc] init];
    [self.window makeKeyAndVisible];
    return YES;
}

@end
