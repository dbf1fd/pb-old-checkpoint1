#import <UIKit/UIKit.h>
#import "ROGLicenseGate.h"
#import "ROGOverlayUI.h"

static BOOL gBootstrapped = NO;

static void rogStartOverlayFlow(void) {
    ROGLicenseGate *gate = [ROGLicenseGate shared];
    if ([gate isLicensed]) {
        [[ROGOverlayUI shared] show];
        [gate startHeartbeatWithLostHandler:^(NSString *reason) {
            [[ROGOverlayUI shared] hideAll];
            [gate showActivationPromptWithMessage:reason onActivated:^{
                [[ROGOverlayUI shared] show];
                [gate startHeartbeatWithLostHandler:^(NSString *r2) {
                    [[ROGOverlayUI shared] hideAll];
                }];
            }];
        }];
    } else {
        [gate showActivationPromptWithMessage:nil onActivated:^{
            [[ROGOverlayUI shared] show];
            [gate startHeartbeatWithLostHandler:^(NSString *reason) {
                [[ROGOverlayUI shared] hideAll];
                [gate showActivationPromptWithMessage:reason onActivated:^{
                    [[ROGOverlayUI shared] show];
                }];
            }];
        }];
    }
}

__attribute__((constructor))
static void ROGMacroOverlayEntry(void) {
    [[NSNotificationCenter defaultCenter] addObserverForName:UIApplicationDidBecomeActiveNotification
                                                      object:nil
                                                       queue:[NSOperationQueue mainQueue]
                                                  usingBlock:^(NSNotification *note) {
        if (gBootstrapped) return;
        gBootstrapped = YES;
        dispatch_after(dispatch_time(DISPATCH_TIME_NOW, (int64_t)(1.5 * NSEC_PER_SEC)), dispatch_get_main_queue(), ^{
            rogStartOverlayFlow();
        });
    }];
}
