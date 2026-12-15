package io.github.fsixteen.common.structure.utils;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.yaml.snakeyaml.Yaml;

import io.github.fsixteen.common.structure.constants.Constant;

/**
 * 获取项目信息.
 * 
 * @author FSixteen
 * @since V1.0.0
 */
public class ProjectUtils {

    /** 日志. */
    private static final Logger LOGGER = Logger.getLogger(ProjectUtils.class.getName());

    /** 已输出告警的键. */
    private static final Set<String> WARNED_KEYS = ConcurrentHashMap.newKeySet();

    /** Active 环境变量. */
    private static final String SPRING_PROFILES_ACTIVE = "spring.profiles.active";

    /** 标准 Active 环境变量. */
    private static final String STANDARD_ENV_SPRING_PROFILES_ACTIVE = "SPRING_PROFILES_ACTIVE";

    /** Active 环境变量. */
    private static final String ENV_SPRING_PROFILES_ACTIVE = "__SPRING_PROFILES_ACTIVE__";

    /** 项目编码环境变量. */
    public static final String PROJECT_KEY = "project.code";

    /** 标准项目编码环境变量. */
    private static final String STANDARD_ENV_PROJECT_KEY = "PROJECT_CODE";

    /** 项目编码环境变量. */
    public static final String ENV_PROJECT_KEY = "__PROJECT_CODE__";

    /** SnakeYAML 类名. */
    private static final String YAML_CLASS = "org.yaml.snakeyaml.Yaml";

    /** SnakeYAML 是否可用. */
    private static final boolean YAML_AVAILABLE = isClassPresent(YAML_CLASS);

    static {
        if (!YAML_AVAILABLE) {
            LOGGER.warning("SnakeYAML is not available; YAML configuration files will be ignored.");
        }
    }

    /** 项目编码最小值. */
    private static final long MIN_PROJECT_CODE = 0L;

    /** 项目编码最大值. */
    private static final long MAX_PROJECT_CODE = (1L << Constant.PROJ_LENGTH) - 1L;

    /** 项目编码低 10 位掩码. */
    private static final long PROJECT_CODE_MASK = (1L << Constant.PROJ_OFFSET) - 1L;

    private ProjectUtils() {
    }

    /**
     * 判断指定类是否可用.
     *
     * @param className 类名
     * @return boolean
     */
    private static boolean isClassPresent(String className) {
        try {
            Class.forName(className, false, ProjectUtils.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException | LinkageError | SecurityException e) {
            return false;
        }
    }

    /**
     * 输出一次告警.
     *
     * @param key     告警键
     * @param message 告警内容
     * @param error   异常，可为 null
     */
    private static void warnOnce(String key, String message, Throwable error) {
        if (WARNED_KEYS.add(key)) {
            if (null == error) {
                LOGGER.warning(message);
            } else {
                LOGGER.log(Level.WARNING, message, error);
            }
        }
    }

    /**
     * 获取项目编码.
     * 
     * @param yaml Map对象
     * @return String
     */
    private static final String readByYaml(Map<?, ?> yaml, String key) {
        if (null == yaml || yaml.isEmpty()) {
            return null;
        }
        String[] keys = key.split("\\.");
        Object yamlTemp = yaml;
        for (String k : keys) {
            if (!(yamlTemp instanceof Map)) {
                return null;
            }
            Map<?, ?> yamlMap = (Map<?, ?>) yamlTemp;
            if (!yamlMap.containsKey(k)) {
                return null;
            }
            yamlTemp = yamlMap.get(k);
        }
        return null == yamlTemp ? null : yamlTemp.toString();
    }

    /**
     * 获取项目编码.
     * 
     * @param props Properties对象
     * @return String
     */
    private static final String readByProperties(Properties props, String key) {
        if (null == props || props.isEmpty()) {
            return null;
        }
        return props.getProperty(key, null);
    }

    /**
     * 获取项目编码.
     * 
     * @param fileName 文件名
     * @return String
     */
    private static final String readByFile(String fileName, String key) {
        if (fileName.endsWith(".yml") || fileName.endsWith(".yaml")) {
            // SnakeYAML 不存在时跳过 YAML，继续尝试 properties 配置.
            if (!YAML_AVAILABLE) {
                return null;
            }
            try (InputStream is = ProjectUtils.class.getResourceAsStream(fileName)) {
                if (null != is) {
                    try (InputStreamReader isr = new InputStreamReader(is, StandardCharsets.UTF_8)) {
                        Iterator<Object> node = new Yaml().loadAll(isr).iterator();
                        while (node.hasNext()) {
                            Object ele = node.next();
                            if (ele instanceof Map<?, ?>) {
                                Map<?, ?> s = Map.class.cast(ele);
                                return readByYaml(s, key);
                            }
                        }
                    } catch (LinkageError e) {
                        warnOnce(fileName, "Failed to load SnakeYAML while reading " + fileName + "; YAML configuration will be ignored.", e);
                        return null;
                    } catch (Exception e) {
                        warnOnce(fileName, "Failed to parse YAML configuration " + fileName + "; the file will be ignored.", e);
                        return null;
                    }
                }
            } catch (IOException e) {
                warnOnce(fileName, "Failed to read YAML configuration " + fileName + "; the file will be ignored.", e);
                return null;
            }
        }
        if (fileName.endsWith(".properties")) {
            Properties props = new Properties();
            try (InputStream is = ProjectUtils.class.getResourceAsStream(fileName)) {
                if (null != is) {
                    props.load(new InputStreamReader(is, StandardCharsets.UTF_8));
                    return readByProperties(props, key);
                }
            } catch (IOException e) {
                warnOnce(fileName, "Failed to read properties configuration " + fileName + "; the file will be ignored.", e);
                return null;
            }
        }
        return null;
    }

    /**
     * 判断字符串是否为空.
     *
     * @param value 字符串
     * @return boolean
     */
    private static boolean isBlank(String value) {
        return null == value || value.trim().isEmpty();
    }

    /**
     * 获取环境变量，优先使用标准名称，兼容旧名称.
     *
     * @param standardName 标准环境变量名
     * @param legacyName   兼容环境变量名
     * @return String
     */
    private static String getEnv(String standardName, String legacyName) {
        String value = System.getenv(standardName);
        if (null == value || value.trim().isEmpty()) {
            value = System.getenv(legacyName);
        }
        return value;
    }

    /**
     * 构建 Profile 配置文件列表.
     *
     * <p>
     * Spring Boot 支持逗号分隔多个 Profile，后声明的 Profile 优先级更高，因此这里按 Profile 逆序构建文件列表.
     *
     * @param active 激活的 Profile
     * @return String[]
     */
    private static String[] buildActiveFiles(String active) {
        if (null == active || active.trim().isEmpty()) {
            return new String[0];
        }
        String[] profiles = active.split(",");
        List<String> files = new ArrayList<>();
        for (int i = profiles.length - 1; i >= 0; i--) {
            String profile = profiles[i].trim();
            if (profile.isEmpty()) {
                continue;
            }
            files.add("/application-" + profile + ".yml");
            files.add("/application-" + profile + ".yaml");
            files.add("/application-" + profile + ".properties");
            files.add("/bootstrap-" + profile + ".yml");
            files.add("/bootstrap-" + profile + ".yaml");
            files.add("/bootstrap-" + profile + ".properties");
        }
        return files.toArray(new String[0]);
    }

    /**
     * 获取原始项目编码（未左移），取值范围 0~4095.
     *
     * <p>
     * 大于 4095 且低 10 位为 0 的旧版已左移值会自动还原；无法识别时返回
     * {@link Constant#DEFAULT_PROJECT_CODE}.
     *
     * @return long
     */
    public static final long getProjectCode() {
        String[] files = new String[] { "/application.yml", "/application.yaml", "/application.properties", "/bootstrap.yml", "/bootstrap.yaml",
            "/bootstrap.properties" };
        // 尝试读取 ${SPRING_PROFILES_ACTIVE}
        String active = getEnv(STANDARD_ENV_SPRING_PROFILES_ACTIVE, ENV_SPRING_PROFILES_ACTIVE);
        if (null == active || active.isEmpty()) {
            active = System.getProperty(SPRING_PROFILES_ACTIVE);
        }
        if (null == active || active.isEmpty()) {
            for (String file : files) {
                String code = readByFile(file, SPRING_PROFILES_ACTIVE);
                if (null != code && !code.isEmpty()) {
                    active = code;
                    break;
                }
            }
        }
        // 若存在 ${SPRING_PROFILES_ACTIVE}, 组装可用文件列表名称
        String[] activeFiles = buildActiveFiles(active);

        String projectCode = getEnv(STANDARD_ENV_PROJECT_KEY, ENV_PROJECT_KEY);
        if (null == projectCode || projectCode.isEmpty()) {
            projectCode = System.getProperty(PROJECT_KEY);
        }
        if (null == projectCode || projectCode.isEmpty()) {
            for (String file : activeFiles) {
                String code = readByFile(file, PROJECT_KEY);
                if (null != code && !code.isEmpty()) {
                    projectCode = code;
                    break;
                }
            }
        }
        if (null == projectCode || projectCode.isEmpty()) {
            for (String file : files) {
                String code = readByFile(file, PROJECT_KEY);
                if (null != code && !code.isEmpty()) {
                    projectCode = code;
                    break;
                }
            }
        }
        return parseProjectCode(projectCode);
    }

    /**
     * 解析项目编码.
     *
     * <p>
     * 原始项目编码范围为 0~4095。对于大于 4095 且低 10 位为 0 的值，
     * 按旧版已左移值自动还原，并输出一次告警。对于无法自动判断的
     * 1024、2048、3072，按原始项目编码处理，并输出一次歧义告警。
     *
     * @param projectCode 项目编码文本
     * @return long
     */
    private static long parseProjectCode(String projectCode) {
        if (isBlank(projectCode)) {
            return Constant.DEFAULT_PROJECT_CODE;
        }

        long code;
        try {
            code = Long.parseLong(projectCode.trim());
        } catch (NumberFormatException e) {
            warnOnce("project.code.invalid", "Invalid project.code value: " + projectCode + "; using default project code 0.", e);
            return Constant.DEFAULT_PROJECT_CODE;
        }

        if (code < MIN_PROJECT_CODE) {
            warnOnce("project.code.invalid", "Invalid project.code value: " + code + "; using default project code 0.", null);
            return Constant.DEFAULT_PROJECT_CODE;
        }

        if (code <= MAX_PROJECT_CODE) {
            if (code > 0 && (code & PROJECT_CODE_MASK) == 0) {
                warnOnce(
                    "project.code.ambiguous." + code, "project.code=" + code + " is ambiguous: it can be a raw project code or a legacy shifted value. "
                        + "Using it as raw project code " + code + ". If it was intended as legacy, convert it to " + (code >> Constant.PROJ_OFFSET) + ".",
                    null);
            }
            return code;
        }

        if (code <= Constant.PROJ_END && (code & PROJECT_CODE_MASK) == 0) {
            long rawCode = code >> Constant.PROJ_OFFSET;
            warnOnce("project.code.legacy", "project.code=" + code + " looks like a legacy shifted value; using raw project code " + rawCode
                + ". Please update configuration to " + rawCode + ".", null);
            return rawCode;
        }

        warnOnce("project.code.invalid", "Invalid project.code value: " + code + "; expected 0~4095 or a legacy shifted value. Using default project code 0.",
            null);
        return Constant.DEFAULT_PROJECT_CODE;
    }

}
