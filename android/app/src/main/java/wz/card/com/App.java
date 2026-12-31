package wz.card.com;

import android.app.Application;

/** 应用入口：最早初始化，注册主菜单音乐的前后台监听（计数基准从这里开始，避免晚注册错位） */
public class App extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        CrashReporter.install(this);
        MenuMusic.watch(this);
    }
}
