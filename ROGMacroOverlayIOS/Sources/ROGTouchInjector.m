#import "ROGTouchInjector.h"

@implementation ROGTouchInjector

+ (instancetype)shared {
    static ROGTouchInjector *inst;
    static dispatch_once_t onceToken;
    dispatch_once(&onceToken, ^{
        inst = [[ROGTouchInjector alloc] init];
    });
    return inst;
}

- (void)evalTouchAction:(NSString *)action slot:(NSInteger)slot normPt:(CGPoint)pt {
    NSString *js = [NSString stringWithFormat:@"window.__rogTouch && window.__rogTouch('%@',%ld,%.5f,%.5f);",
                    action, (long)(slot % 4), (double)pt.x, (double)pt.y];
    dispatch_async(dispatch_get_main_queue(), ^{
        WKWebView *wv = self.webView;
        if (!wv) return;
        [wv evaluateJavaScript:js completionHandler:nil];
    });
}

- (void)touchDownAtSlot:(NSInteger)slot normalizedPoint:(CGPoint)normPt {
    [self evalTouchAction:@"down" slot:slot normPt:normPt];
}

- (void)touchMoveAtSlot:(NSInteger)slot normalizedPoint:(CGPoint)normPt {
    [self evalTouchAction:@"move" slot:slot normPt:normPt];
}

- (void)touchUpAtSlot:(NSInteger)slot {
    [self evalTouchAction:@"up" slot:slot normPt:CGPointMake(0.5, 0.5)];
}

- (void)flushAllSlots {
    [self evalTouchAction:@"flush" slot:0 normPt:CGPointMake(0.5, 0.5)];
}

@end
