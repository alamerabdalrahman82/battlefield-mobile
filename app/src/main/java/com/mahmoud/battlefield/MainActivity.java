package com.mahmoud.battlefield;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.WindowManager;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

public class MainActivity extends Activity {
    private GameView gv;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN,
                WindowManager.LayoutParams.FLAG_FULLSCREEN);
        gv = new GameView(this);
        setContentView(gv);
    }

    @Override
    protected void onPause() {
        super.onPause();
        gv.pause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        gv.resume();
    }

    public static class GameView extends SurfaceView implements SurfaceHolder.Callback, Runnable {
        private final SurfaceHolder holder;
        private final Paint paint = new Paint();
        private final Random random = new Random();
        private Thread thread;
        private boolean running = false;
        private int width, height;
        private long lastTime;

        private float touchX, touchY;
        private boolean shooting;
        private float joyX, joyY;
        private boolean joyActive;

        private Player player;
        private List<Bullet> bullets = new ArrayList<>();
        private List<Enemy> enemies = new ArrayList<>();
        private List<Particle> particles = new ArrayList<>();

        private int score = 0;
        private int health = 100;
        private long enemySpawnTimer = 0;
        private long shootCooldown = 0;

        public GameView(Context context) {
            super(context);
            holder = getHolder();
            holder.addCallback(this);
            setFocusable(true);
        }

        @Override
        public void surfaceCreated(SurfaceHolder holder) {
            width = getWidth();
            height = getHeight();
            if (width == 0 || height == 0) {
                width = 1080;
                height = 1920;
            }
            player = new Player(width / 2f, height / 2f);
            running = true;
            thread = new Thread(this);
            thread.start();
        }

        @Override
        public void surfaceChanged(SurfaceHolder holder, int format, int w, int h) {
            width = w;
            height = h;
        }

        @Override
        public void surfaceDestroyed(SurfaceHolder holder) {
            running = false;
            while (true) {
                try {
                    thread.join();
                    break;
                } catch (InterruptedException e) {
                    // retry
                }
            }
        }

        public void pause() {
            running = false;
        }

        public void resume() {
            running = true;
        }

        @Override
        public void run() {
            lastTime = System.nanoTime();
            double ns = 1000000000.0 / 60.0;
            double delta = 0;
            while (running) {
                long now = System.nanoTime();
                delta += (now - lastTime) / ns;
                lastTime = now;
                while (delta >= 1) {
                    update();
                    delta--;
                }
                draw();
            }
        }

        private void update() {
            long now = System.nanoTime();

            if (joyActive) {
                float speed = 6f;
                player.x += joyX * speed;
                player.y += joyY * speed;
                player.x = Math.max(30, Math.min(width - 30, player.x));
                player.y = Math.max(30, Math.min(height - 30, player.y));
                if (Math.abs(joyX) > 0.01f || Math.abs(joyY) > 0.01f) {
                    player.angle = (float) Math.toDegrees(Math.atan2(-joyY, joyX));
                }
            }

            if (shooting && now > shootCooldown) {
                float dx = touchX - player.x;
                float dy = touchY - player.y;
                float dist = (float) Math.hypot(dx, dy);
                if (dist > 0) {
                    dx /= dist;
                    dy /= dist;
                }
                bullets.add(new Bullet(player.x, player.y, dx, dy, 14f, Color.YELLOW));
                shootCooldown = now + (long) 200000000;
            }

            Iterator<Bullet> bi = bullets.iterator();
            while (bi.hasNext()) {
                Bullet b = bi.next();
                b.update();
                if (b.x < 0 || b.x > width || b.y < 0 || b.y > height) {
                    bi.remove();
                }
            }

            if (now > enemySpawnTimer) {
                int side = random.nextInt(4);
                float ex, ey;
                switch (side) {
                    case 0:
                        ex = random.nextFloat() * width;
                        ey = -50;
                        break;
                    case 1:
                        ex = random.nextFloat() * width;
                        ey = height + 50;
                        break;
                    case 2:
                        ex = -50;
                        ey = random.nextFloat() * height;
                        break;
                    default:
                        ex = width + 50;
                        ey = random.nextFloat() * height;
                        break;
                }
                enemies.add(new Enemy(ex, ey, player));
                enemySpawnTimer = now + (long) 1200000000;
            }

            Iterator<Enemy> ei = enemies.iterator();
            while (ei.hasNext()) {
                Enemy e = ei.next();
                e.update();

                if (e.distTo(player) < 30f) {
                    health -= 2;
                    ei.remove();
                    addExplosion(player.x, player.y, Color.RED);
                    if (health <= 0) {
                        health = 100;
                        score = 0;
                        bullets.clear();
                        enemies.clear();
                        player.x = width / 2f;
                        player.y = height / 2f;
                    }
                }

                for (Bullet b : bullets) {
                    if (e.distTo(b) < 25f) {
                        ei.remove();
                        bullets.remove(b);
                        score += 100;
                        addExplosion(e.x, e.y, Color.RED);
                        break;
                    }
                }
            }

            Iterator<Particle> pi = particles.iterator();
            while (pi.hasNext()) {
                Particle p = pi.next();
                p.update();
                if (p.life <= 0) pi.remove();
            }
        }

        private void addExplosion(float x, float y, int color) {
            for (int i = 0; i < 14; i++) {
                float angle = random.nextFloat() * 6.28318f;
                float speed = 2f + random.nextFloat() * 5f;
                particles.add(new Particle(x, y,
                        (float) Math.cos(angle) * speed,
                        (float) Math.sin(angle) * speed,
                        color, 45));
            }
        }

        private void draw() {
            Canvas c = null;
            try {
                c = holder.lockCanvas();
                if (c == null) return;

                c.drawColor(Color.rgb(34, 139, 34));
                paint.setColor(Color.rgb(139, 69, 19));
                c.drawRect(0, height * 0.72f, width, height, paint);
                paint.setColor(Color.rgb(0, 100, 0));
                c.drawRect(0, height * 0.68f, width, height * 0.72f, paint);

                for (Enemy e : enemies) e.draw(c, paint);
                for (Bullet b : bullets) b.draw(c, paint);
                for (Particle p : particles) p.draw(c, paint);
                player.draw(c, paint);

                paint.setColor(Color.WHITE);
                paint.setTextSize(42);
                paint.setTextAlign(Paint.Align.LEFT);
                c.drawText("SCORE: " + score, 20, 60, paint);
                c.drawText("HEALTH: " + health, 20, 120, paint);

                paint.setColor(Color.YELLOW);
                c.drawCircle(width - 70, 70, 35, paint);
                paint.setColor(Color.BLACK);
                paint.setTextSize(30);
                c.drawText("FIRE", width - 100, 78, paint);

                if (joyActive) {
                    paint.setColor(Color.argb(90, 255, 255, 255));
                    c.drawCircle(120, height - 120, 85, paint);
                    paint.setColor(Color.argb(160, 90, 90, 90));
                    c.drawCircle(120 + joyX * 50, height - 120 + joyY * 50, 32, paint);
                }
            } finally {
                if (c != null) holder.unlockCanvasAndPost(c);
            }
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            int action = event.getActionMasked();
            float x = event.getX();
            float y = event.getY();

            if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_MOVE) {
                if (x < width * 0.38f) {
                    joyActive = true;
                    joyX = (x - 120f) / 90f;
                    joyY = (y - (height - 120f)) / 90f;
                    float len = (float) Math.hypot(joyX, joyY);
                    if (len > 1f) {
                        joyX /= len;
                        joyY /= len;
                    }
                    shooting = false;
                } else {
                    joyActive = false;
                    joyX = 0;
                    joyY = 0;
                    touchX = x;
                    touchY = y;
                    shooting = true;
                }
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                joyActive = false;
                joyX = 0;
                joyY = 0;
                shooting = false;
            }
            return true;
        }
    }

    static abstract class GameObject {
        float x, y;
        abstract void update();
        abstract void draw(Canvas c, Paint p);
    }

    static class Player extends GameObject {
        float angle = 0;

        Player(float x, float y) {
            this.x = x;
            this.y = y;
        }

        @Override
        void update() {
        }

        @Override
        void draw(Canvas c, Paint p) {
            p.setColor(Color.BLUE);
            c.save();
            c.translate(x, y);
            c.rotate(angle);
            p.setStyle(Paint.Style.FILL);
            c.drawRect(-12, -20, 12, 20, p);
            p.setColor(Color.DKGRAY);
            c.drawRect(-5, -26, 5, -20, p);
            c.restore();
        }
    }

    static class Bullet extends GameObject {
        float dx, dy, speed;
        int color;

        Bullet(float x, float y, float dx, float dy, float speed, int color) {
            this.x = x;
            this.y = y;
            this.dx = dx;
            this.dy = dy;
            this.speed = speed;
            this.color = color;
        }

        @Override
        void update() {
            x += dx * speed;
            y += dy * speed;
        }

        @Override
        void draw(Canvas c, Paint p) {
            p.setColor(color);
            c.drawCircle(x, y, 5, p);
        }
    }

    static class Enemy extends GameObject {
        private final Player target;
        float hp = 3;

        Enemy(float x, float y, Player target) {
            this.x = x;
            this.y = y;
            this.target = target;
        }

        @Override
        void update() {
            float dx = target.x - x;
            float dy = target.y - y;
            float dist = (float) Math.hypot(dx, dy);
            if (dist > 0) {
                x += (dx / dist) * 2.6f;
                y += (dy / dist) * 2.6f;
            }
        }

        @Override
        void draw(Canvas c, Paint p) {
            p.setColor(Color.RED);
            c.drawRect(x - 16, y - 16, x + 16, y + 16, p);
            p.setColor(Color.BLACK);
            c.drawRect(x - 16, y - 16, x + 16, y - 11, p);
        }

        float distTo(GameObject o) {
            return (float) Math.hypot(x - o.x, y - o.y);
        }
    }

    static class Particle {
        float x, y, vx, vy;
        int life;
        int color;

        Particle(float x, float y, float vx, float vy, int color, int life) {
            this.x = x;
            this.y = y;
            this.vx = vx;
            this.vy = vy;
            this.color = color;
            this.life = life;
        }

        void update() {
            x += vx;
            y += vy;
            life--;
            vx *= 0.94f;
            vy *= 0.94f;
        }

        void draw(Canvas c, Paint p) {
            p.setColor(color);
            c.drawRect(x - 2, y - 2, x + 2, y + 2, p);
        }
    }
}