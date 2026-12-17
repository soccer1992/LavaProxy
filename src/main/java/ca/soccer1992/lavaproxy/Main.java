package ca.soccer1992.lavaproxy;
import ca.soccer1992.lavaproxy.commands.*;
import ca.soccer1992.lavaproxy.eventhandlers.Handler;
import ca.soccer1992.lavaproxy.eventhandlers.PlayerEventHandler;
import ca.soccer1992.lavaproxy.utils.EncryptionUtils;
import com.mojang.brigadier.tree.CommandNode;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.util.AttributeKey;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;


public class Main {
    public static final AttributeKey<Connection> READER =
            AttributeKey.valueOf("connection");
    public static final AttributeKey<Connection> BACKEND =
            AttributeKey.valueOf("backend");

    public static final HashMap<String, String> translations = new HashMap<>();
    public static LavaDispatcher dispatcher = new LavaDispatcher();
    public static final EventLoopGroup nettyGroup = new NioEventLoopGroup();
    public static final EventLoopGroup bossGroup = new NioEventLoopGroup(4);

    public static Config mainConfig = new Config();

    public static int CON_AMOUNT = 0;
    public static final Map<UUID, Player> players = new ConcurrentHashMap<>();
    public static KeyPair encryptionKey;
    public static ArrayList<Handler> eventHandlers = new ArrayList<>();
    public static UUID session_id = UUID.randomUUID(); // whoever made this at mojang needs to be fired, WHY DO I HAVE TO DO THIS
    public static ConsoleSender console = new ConsoleSender();
    public static NettyServer server;
    public static CommandNode getCommand(String cmd){
        return dispatcher.getRoot().getChild(cmd);
    }
    public static Player getPlayerFromName(String username){
        for(Player a:players.values())if(a.name.equalsIgnoreCase(username))return a;
        return null;
    }
    public static ArrayList<Player> getPlayersOnServer(String server){
        return players.values().stream()
                .filter(player -> server.equalsIgnoreCase(player.con.connectedServer.name))
                .collect(Collectors.toCollection(ArrayList::new));
    }

    public static void main(String[] args) throws Exception {
        translations.put("backend.player.disconnect","<red>You have been disconnected from {serverName}: {message}</red>");
        translations.put("log.ping","{ip} has pinged");
        translations.put("log.command","{player} has ran command: {command}");
        translations.put("backend.transfer","{player} is getting transfered to: {host}:{port}");
        translations.put("log.connect","{player} ({ipHost}) has started login.");
        translations.put("log.connected","{player} has connected to {serverName}.");
        translations.put("error.unsupported","<red>Your protocol is too old/new for LavaProxy.</red>");
        translations.put("log.disconnect","{player} has disconnected for: {message}");
        translations.put("log.brand","{player} brand: {brand}");
        translations.put("backend.disconnect","{player} has disconnected from {serverName}: {message}");
        translations.put("backend.brand","{backendBrand} [LavaProxy]");
        translations.put("connect.alreadyConnected","<red>You are already connected to this server</red>");
        translations.put("connect.notExist","<red>This server does not exist</red>");
        translations.put("command.server.hover_msg","Connect to {serverName}");
        translations.put("command.server.default_msg","<yellow>You are currently connected to {serverName}</yellow>");
        translations.put("command.server.too_many","<red>There are too many servers to list.</red>");
        translations.put("command.noPermission","<red>You do not have permission to run this command.</red>");
        translations.put("proxy.shutdown","Shutting down");

        //System.out.println(root.value.values());
        //root = new CompoundTag("root");
        //root.put(new StringTag("name","hello"));
        //System.out.println(root.);
        //NBTWriter.write(root, new FileOutputStream("world.dat"), false, true); // true = gzip
        System.out.println("Loading configuration");
        int port = mainConfig.loadConfig("config.toml", "", mainConfig, "");
        encryptionKey = EncryptionUtils.createRsaPair(mainConfig.keySize);
        dispatcher.register(new ServerCommand());
        dispatcher.register(new EndCommand());

        eventHandlers.addFirst(new PlayerEventHandler());
        server = new NettyServer(port);
        listenForStop(server);
        server.start();

    }
    // Hosting panels stop a server by typing a command into its console: "end" for Velocity, "stop" for most others.
    private static void listenForStop(NettyServer server) {
        Thread console = new Thread(() -> {
            try (BufferedReader in = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8))) {
                String line;
                while ((line = in.readLine()) != null) {
                    String command = line.trim();
                    //if (command.equalsIgnoreCase("end") || command.equalsIgnoreCase("stop")) {
                    //    System.out.println("Shutting down...");
                    //    server.stop();
                    //    return;
                    //}
                    Main.console.executeCommand(command);
                    
                }
            } catch (IOException ignored) {
                // no console attached
            }
        }, "console");
        console.setDaemon(true);
        console.start();
    }
}
