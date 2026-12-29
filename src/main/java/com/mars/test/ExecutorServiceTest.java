package com.mars.test;

import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

public class ExecutorServiceTest {

	public static void main(String[] args) throws InterruptedException {
		// 创建一个固定大小的线程池

		ExecutorService service = Executors.newFixedThreadPool(3);
		for (int i = 0; i < 6000000; i++) {

			MyThread thread = new MyThread();
			thread.setName("gebo" + i);
			// 在未来某个时间执行给定的命令

			service.execute(thread);
		}

		// 关闭启动线程

		service.shutdown();

		// 等待子线程结束，再继续执行下面的代码

		service.awaitTermination(Long.MAX_VALUE, TimeUnit.DAYS);

		System.out.println("all thread complete");
	}

	static class MyThread implements Runnable {
		public String name;

		public String getName() {
			return name;
		}

		public void setName(String name) {
			this.name = name;
		}

		public void run() {
			System.out.println(this.name);
			try {
				Random r = new Random();

				if (r.nextInt() % 3 == 0) {
					Thread.sleep(3000);
				} else if (r.nextInt() % 3 == 1) {
					throw new Exception("hello");
				}

			} catch (Exception e) {
				// TODO Auto-generated catch block
				e.printStackTrace();
			}
		}

	}

}
