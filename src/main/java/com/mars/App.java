package com.mars;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.embedded.ConfigurableEmbeddedServletContainer;
import org.springframework.boot.context.embedded.EmbeddedServletContainerCustomizer;
import org.springframework.boot.web.support.SpringBootServletInitializer;
import org.springframework.scheduling.annotation.EnableScheduling;

import com.forte.component.forcoolqhttpapi.CoolQHttpApplication;
import com.mars.alert.jobDetailhandler.JobDetailsThreadPool;
import com.mars.tools.qqrobot.MyRobot;
import com.mars.util.MarsUtil;

@SpringBootApplication
@EnableScheduling
public class App extends SpringBootServletInitializer implements EmbeddedServletContainerCustomizer {

	private static final Logger logger = LoggerFactory.getLogger(App.class);

	public static void main(String[] args) {
		logger.info("[jar version]" + "mars-alert.2020-05-07-17-41-37.tar.gz");
		// start pool
		JobDetailsThreadPool.getPool();
		// start qq robot
//		if ("on".equalsIgnoreCase(MarsUtil.getPropertiesValue("params.MyRobot.switch"))) {
//			CoolQHttpApplication application = new CoolQHttpApplication();
//			application.run(new MyRobot());
//		}
		// start spring
		SpringApplication.run(App.class, args);

	}

	@Override
	public void customize(ConfigurableEmbeddedServletContainer container) {
		// TODO Auto-generated method stub
		container.setPort(8082);
	}

}