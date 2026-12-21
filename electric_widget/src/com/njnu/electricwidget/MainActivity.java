package com.njnu.electricwidget;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.ListView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

public class MainActivity extends Activity {

    private static final String[] AREA_NAMES = {"西区", "东区", "北区", "新北区"};
    private static final String[] AREA_ITEM = {"30", "34", "32", "35"};
    private static final String[] AREA_APP = {"8", "7", "8", "8"};
    private static final String[] AREA_TREE_NAME = {"仙林西区", "仙林东区", "仙林北区", "新北区"};
    private static final String PLACEHOLDER = "请选择";

    private View rowArea;
    private View rowBuilding;
    private View rowFloor;
    private View rowRoom;
    private TextView tvAreaValue;
    private TextView tvBuildingValue;
    private TextView tvFloorValue;
    private TextView tvRoomValue;
    private TextView tvStatus;
    private TextView tvHeroValue;
    private TextView tvHeroSub;
    private Switch swDark;
    private SeekBar sbAlpha;
    private TextView tvAlphaValue;
    private int themeMode = 0;

    private List<Api.Node> buildingNodes = new ArrayList<Api.Node>();
    private List<Api.Node> floorNodes = new ArrayList<Api.Node>();
    private List<Api.Node> roomNodes = new ArrayList<Api.Node>();

    private int areaIndex = -1;
    private String rootId;
    private final String[] chosenIds = new String[4];
    private final String[] chosenNames = new String[4];

    private int generation = 0;
    // 打开页面恢复上次选择时，忽略弹窗/状态回调造成的重复加载或误自动保存
    private boolean restoring = false;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private interface PickCallback {
        void onPicked(int position);
    }

    private interface NodesCallback {
        void onLoaded(List<Api.Node> nodes);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        SharedPreferences pre = getSharedPreferences(ElectricWidgetProvider.PREFS, MODE_PRIVATE);
        themeMode = pre.getInt(ElectricWidgetProvider.KEY_THEME_MODE, 0);
        boolean darkTheme = resolveDark(themeMode);
        setTheme(darkTheme ? R.style.AppThemeDark : R.style.AppThemeLight);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        applySystemBars(darkTheme);

        rowArea = findViewById(R.id.row_area);
        rowBuilding = findViewById(R.id.row_building);
        rowFloor = findViewById(R.id.row_floor);
        rowRoom = findViewById(R.id.row_room);
        tvAreaValue = findViewById(R.id.tv_area_value);
        tvBuildingValue = findViewById(R.id.tv_building_value);
        tvFloorValue = findViewById(R.id.tv_floor_value);
        tvRoomValue = findViewById(R.id.tv_room_value);
        tvStatus = findViewById(R.id.tv_status);
        tvHeroValue = findViewById(R.id.tv_hero_value);
        tvHeroSub = findViewById(R.id.tv_hero_sub);
        swDark = findViewById(R.id.sw_dark);
        sbAlpha = findViewById(R.id.sb_alpha);
        tvAlphaValue = findViewById(R.id.tv_alpha_value);

        styleSwitch(swDark);
        swDark.setChecked(darkTheme);
        swDark.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(android.widget.CompoundButton buttonView, boolean isChecked) {
                setThemeMode(isChecked ? 2 : 1);
            }
        });

        SharedPreferences alphaSp = getSharedPreferences(ElectricWidgetProvider.PREFS, MODE_PRIVATE);
        int transparency = alphaSp.getInt(ElectricWidgetProvider.KEY_BG_TRANSPARENCY, 0);
        if (transparency < 0) {
            transparency = 0;
        }
        if (transparency > 100) {
            transparency = 100;
        }
        sbAlpha.setProgress(transparency);
        tvAlphaValue.setText(transparency + "%");
        sbAlpha.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                tvAlphaValue.setText(progress + "%");
                if (fromUser) {
                    getSharedPreferences(ElectricWidgetProvider.PREFS, MODE_PRIVATE)
                            .edit()
                            .putInt(ElectricWidgetProvider.KEY_BG_TRANSPARENCY, progress)
                            .apply();
                    ElectricWidgetProvider.updateNow(MainActivity.this);
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });

        rowArea.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pickArea();
            }
        });
        rowBuilding.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pickBuilding();
            }
        });
        rowFloor.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pickFloor();
            }
        });
        rowRoom.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pickRoom();
            }
        });

        Button saveButton = findViewById(R.id.btn_save);
        saveButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                saveAndRefresh(false);
            }
        });

        View pinButton = findViewById(R.id.btn_pin);
        pinButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                requestPinWidget();
            }
        });

        View refreshButton = findViewById(R.id.btn_refresh);
        refreshButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                SharedPreferences sp = getSharedPreferences(ElectricWidgetProvider.PREFS, MODE_PRIVATE);
                String nodeId = sp.getString(ElectricWidgetProvider.KEY_NODE_ID, "");
                if (nodeId == null || nodeId.length() == 0) {
                    Toast.makeText(MainActivity.this, "请先选择宿舍并保存", Toast.LENGTH_SHORT).show();
                    return;
                }
                sendRefresh();
                Toast.makeText(MainActivity.this, "正在刷新电费数据…", Toast.LENGTH_SHORT).show();
                handler.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        updateCurrent();
                    }
                }, 2500);
            }
        });

        updateValueTexts();
        restoreSaved();
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateCurrent();
    }

    // ---------- 选择弹窗 ----------

    private void pickArea() {
        final String[] options = AREA_NAMES;
        int current = areaIndex;
        showPicker("选择校区", options, current, new PickCallback() {
            @Override
            public void onPicked(int position) {
                onAreaPicked(position + 1);
            }
        });
    }

    private void pickBuilding() {
        if (areaIndex < 0) {
            Toast.makeText(this, "请先选择校区", Toast.LENGTH_SHORT).show();
            return;
        }
        if (buildingNodes == null || buildingNodes.isEmpty()) {
            Toast.makeText(this, "楼栋列表还没加载好，请稍候", Toast.LENGTH_SHORT).show();
            return;
        }
        String[] options = new String[buildingNodes.size()];
        for (int i = 0; i < buildingNodes.size(); i++) {
            options[i] = buildingNodes.get(i).name;
        }
        showPicker("选择楼栋", options, indexOfId(buildingNodes, chosenIds[1]), new PickCallback() {
            @Override
            public void onPicked(int position) {
                onBuildingPicked(position + 1);
            }
        });
    }

    private void pickFloor() {
        if (areaIndex < 0 || chosenIds[1] == null) {
            Toast.makeText(this, "请先选择楼栋", Toast.LENGTH_SHORT).show();
            return;
        }
        if (floorNodes == null || floorNodes.isEmpty()) {
            Toast.makeText(this, "楼层列表还没加载好，请稍候", Toast.LENGTH_SHORT).show();
            return;
        }
        String[] options = new String[floorNodes.size()];
        for (int i = 0; i < floorNodes.size(); i++) {
            options[i] = floorNodes.get(i).name;
        }
        showPicker("选择楼层", options, indexOfId(floorNodes, chosenIds[2]), new PickCallback() {
            @Override
            public void onPicked(int position) {
                onFloorPicked(position + 1);
            }
        });
    }

    private void pickRoom() {
        if (areaIndex < 0 || chosenIds[2] == null) {
            Toast.makeText(this, "请先选择楼层", Toast.LENGTH_SHORT).show();
            return;
        }
        if (roomNodes == null || roomNodes.isEmpty()) {
            Toast.makeText(this, "房间列表还没加载好，请稍候", Toast.LENGTH_SHORT).show();
            return;
        }
        String[] options = new String[roomNodes.size()];
        for (int i = 0; i < roomNodes.size(); i++) {
            options[i] = roomNodes.get(i).name;
        }
        showPicker("选择房间", options, indexOfId(roomNodes, chosenIds[3]), new PickCallback() {
            @Override
            public void onPicked(int position) {
                onRoomPicked(position + 1);
            }
        });
    }

    private void showPicker(String title, String[] options, int currentIndex, final PickCallback callback) {
        final Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.dialog_picker);

        TextView tvTitle = dialog.findViewById(R.id.tv_picker_title);
        tvTitle.setText(title);
        ListView listView = dialog.findViewById(R.id.lv_options);
        TextView btnCancel = dialog.findViewById(R.id.btn_cancel);

        final String[] items = options;
        final int selected = currentIndex;
        ArrayAdapter<String> adapter = new ArrayAdapter<String>(this, 0, items) {
            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                if (convertView == null) {
                    convertView = LayoutInflater.from(MainActivity.this).inflate(R.layout.item_option, parent, false);
                }
                TextView tvOption = convertView.findViewById(R.id.tv_option);
                TextView tvCheck = convertView.findViewById(R.id.tv_check);
                tvOption.setText(items[position]);
                tvCheck.setVisibility(position == selected ? View.VISIBLE : View.GONE);
                return convertView;
            }
        };
        listView.setAdapter(adapter);
        if (selected >= 0 && selected < items.length) {
            listView.setSelection(selected);
        }
        listView.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                dialog.dismiss();
                callback.onPicked(position);
            }
        });
        btnCancel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
            }
        });

        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.setGravity(Gravity.BOTTOM);
            int height = (int) (getResources().getDisplayMetrics().heightPixels * 0.68f);
            window.setLayout(WindowManager.LayoutParams.MATCH_PARENT, height);
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            window.setDimAmount(0.35f);
        }
        dialog.show();
        if (window != null) {
            window.setLayout(WindowManager.LayoutParams.MATCH_PARENT,
                    (int) (getResources().getDisplayMetrics().heightPixels * 0.68f));
        }
    }

    // ---------- 校区 ----------

    private void onAreaPicked(int position) {
        if (restoring) {
            return;
        }
        generation++;
        final int myGen = generation;
        areaIndex = position - 1;
        rootId = null;
        chosenIds[0] = null;
        chosenNames[0] = null;
        clearBelow(1);
        updateValueTexts();

        if (areaIndex < 0) {
            setStatus("请选择校区、楼栋、楼层和房间");
            return;
        }
        final String itemNum = AREA_ITEM[areaIndex];
        final String appNum = AREA_APP[areaIndex];
        final String treeName = AREA_TREE_NAME[areaIndex];
        setStatus("正在加载楼栋…");

        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    List<Api.Node> lv1 = Api.getLevel(itemNum, appNum, 1, "");
                    Api.Node root = null;
                    for (Api.Node n : lv1) {
                        if (n.name.equals(treeName)) {
                            root = n;
                            break;
                        }
                    }
                    if (root == null) {
                        throw new IllegalStateException("未找到" + treeName);
                    }
                    final String rootIdLocal = root.id;
                    final List<Api.Node> lv2 = Api.getLevel(itemNum, appNum, 2, rootIdLocal);
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            if (myGen != generation) {
                                return;
                            }
                            rootId = rootIdLocal;
                            chosenIds[0] = rootIdLocal;
                            chosenNames[0] = AREA_NAMES[areaIndex];
                            buildingNodes = lv2;
                            clearBelow(2);
                            updateValueTexts();
                            setStatus("请选择楼栋");
                        }
                    });
                } catch (final Exception e) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            if (myGen == generation) {
                                setStatus("加载楼栋失败：" + e.getMessage());
                            }
                        }
                    });
                }
            }
        }).start();
    }

    // ---------- 楼栋 ----------

    private void onBuildingPicked(int position) {
        if (restoring) {
            return;
        }
        chosenIds[1] = null;
        chosenNames[1] = null;
        clearBelow(2);
        updateValueTexts();
        if (areaIndex < 0 || position <= 0 || position > buildingNodes.size()) {
            setStatus(areaIndex < 0 ? "请选择校区、楼栋、楼层和房间" : "请选择楼栋");
            return;
        }
        Api.Node b = buildingNodes.get(position - 1);
        chosenIds[1] = b.id;
        chosenNames[1] = b.name;
        updateValueTexts();
        final int myGen = generation;
        final String itemNum = AREA_ITEM[areaIndex];
        final String appNum = AREA_APP[areaIndex];
        final String parentPath = rootId + "," + b.id;
        setStatus("正在加载楼层…");

        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    final List<Api.Node> lv3 = Api.getLevel(itemNum, appNum, 3, parentPath);
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            if (myGen != generation) {
                                return;
                            }
                            floorNodes = lv3;
                            clearBelow(3);
                            updateValueTexts();
                            setStatus("请选择楼层");
                        }
                    });
                } catch (final Exception e) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            if (myGen == generation) {
                                setStatus("加载楼层失败：" + e.getMessage());
                            }
                        }
                    });
                }
            }
        }).start();
    }

    // ---------- 楼层 ----------

    private void onFloorPicked(int position) {
        if (restoring) {
            return;
        }
        chosenIds[2] = null;
        chosenNames[2] = null;
        clearBelow(3);
        updateValueTexts();
        if (areaIndex < 0 || chosenIds[1] == null || position <= 0 || position > floorNodes.size()) {
            if (areaIndex >= 0) {
                setStatus("请选择楼层");
            }
            return;
        }
        Api.Node f = floorNodes.get(position - 1);
        chosenIds[2] = f.id;
        chosenNames[2] = f.name;
        updateValueTexts();
        final int myGen = generation;
        final String itemNum = AREA_ITEM[areaIndex];
        final String appNum = AREA_APP[areaIndex];
        final String parentPath = rootId + "," + chosenIds[1] + "," + f.id;
        setStatus("正在加载房间…");

        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    final List<Api.Node> lv4 = Api.getLevel(itemNum, appNum, 4, parentPath);
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            if (myGen != generation) {
                                return;
                            }
                            roomNodes = lv4;
                            chosenIds[3] = null;
                            chosenNames[3] = null;
                            updateValueTexts();
                            setStatus("请选择房间");
                        }
                    });
                } catch (final Exception e) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            if (myGen == generation) {
                                setStatus("加载房间失败：" + e.getMessage());
                            }
                        }
                    });
                }
            }
        }).start();
    }

    // ---------- 房间 ----------

    private void onRoomPicked(int position) {
        if (restoring) {
            return;
        }
        chosenIds[3] = null;
        chosenNames[3] = null;
        updateValueTexts();
        if (areaIndex < 0 || chosenIds[2] == null || position <= 0 || position > roomNodes.size()) {
            if (areaIndex >= 0) {
                setStatus("请选择房间");
            }
            return;
        }
        Api.Node r = roomNodes.get(position - 1);
        chosenIds[3] = r.id;
        chosenNames[3] = r.name;
        updateValueTexts();
        if (r.isEnd) {
            setStatus("已选择：" + displayPath() + "，已自动保存");
            saveAndRefresh(true);
        } else {
            setStatus("已选择：" + displayPath());
        }
    }

    // ---------- 公共 ----------

    private void clearBelow(int level) {
        if (level <= 1) {
            buildingNodes = new ArrayList<Api.Node>();
            chosenIds[1] = null;
            chosenNames[1] = null;
        }
        if (level <= 2) {
            floorNodes = new ArrayList<Api.Node>();
            chosenIds[2] = null;
            chosenNames[2] = null;
        }
        if (level <= 3) {
            roomNodes = new ArrayList<Api.Node>();
            chosenIds[3] = null;
            chosenNames[3] = null;
        }
        updateValueTexts();
    }

    private void updateValueTexts() {
        setValueText(tvAreaValue, chosenNames[0]);
        setValueText(tvBuildingValue, chosenNames[1]);
        setValueText(tvFloorValue, chosenNames[2]);
        setValueText(tvRoomValue, chosenNames[3]);
    }

    private void setValueText(TextView view, String value) {
        if (value == null || value.length() == 0) {
            view.setText(PLACEHOLDER);
            view.setTextColor(themeColor(R.attr.colorTextSecondary));
        } else {
            view.setText(value);
            view.setTextColor(themeColor(R.attr.colorTextPrimary));
        }
    }

    private int themeColor(int attr) {
        TypedValue tv = new TypedValue();
        getTheme().resolveAttribute(attr, tv, true);
        return tv.data;
    }

    private boolean resolveDark(int mode) {
        if (mode == 2) {
            return true;
        }
        if (mode == 1) {
            return false;
        }
        int uiMode = getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return uiMode == Configuration.UI_MODE_NIGHT_YES;
    }

    private void applySystemBars(boolean dark) {
        Window window = getWindow();
        window.setStatusBarColor(themeColor(R.attr.colorBg));
        window.setNavigationBarColor(themeColor(R.attr.colorBg));
        View decor = window.getDecorView();
        int flags = decor.getSystemUiVisibility();
        int lightFlags = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        if (dark) {
            flags &= ~lightFlags;
        } else {
            flags |= lightFlags;
        }
        decor.setSystemUiVisibility(flags);
    }

    private void styleSwitch(Switch sw) {
        int accent = themeColor(R.attr.colorAccent);
        int off = themeColor(R.attr.colorSwitchTrackOff);
        int thumbOn = 0xFFFFFFFF;
        int thumbOff = 0xFFE8E8E8;
        sw.setTrackTintList(new ColorStateList(
                new int[][]{new int[]{android.R.attr.state_checked}, new int[]{}},
                new int[]{accent, off}));
        sw.setThumbTintList(new ColorStateList(
                new int[][]{new int[]{android.R.attr.state_checked}, new int[]{}},
                new int[]{thumbOn, thumbOff}));
    }

    private void setThemeMode(int mode) {
        if (mode == themeMode) {
            return;
        }
        themeMode = mode;
        getSharedPreferences(ElectricWidgetProvider.PREFS, MODE_PRIVATE)
                .edit()
                .putInt(ElectricWidgetProvider.KEY_THEME_MODE, mode)
                .apply();
        ElectricWidgetProvider.updateNow(this);
        recreate();
    }

    private boolean isComplete() {
        return areaIndex >= 0 && chosenIds[0] != null && chosenIds[1] != null
                && chosenIds[2] != null && chosenIds[3] != null;
    }

    private String displayPath() {
        StringBuilder sb = new StringBuilder();
        for (String n : chosenNames) {
            if (n == null) {
                break;
            }
            if (sb.length() > 0) {
                sb.append(" / ");
            }
            sb.append(n);
        }
        return sb.toString();
    }

    private void setStatus(String text) {
        tvStatus.setText(text);
    }

    private void saveAndRefresh(boolean auto) {
        if (!isComplete()) {
            Toast.makeText(this, "请先把校区、楼栋、楼层、房间都选好", Toast.LENGTH_SHORT).show();
            return;
        }
        String itemNum = AREA_ITEM[areaIndex];
        String nodeId = chosenIds[0] + "," + chosenIds[1] + "," + chosenIds[2] + "," + chosenIds[3];
        String nodeName = displayPath();
        SharedPreferences sp = getSharedPreferences(ElectricWidgetProvider.PREFS, MODE_PRIVATE);
        sp.edit()
                .putString(ElectricWidgetProvider.KEY_ITEM_NUM, itemNum)
                .putString(ElectricWidgetProvider.KEY_NODE_ID, nodeId)
                .putString(ElectricWidgetProvider.KEY_NODE_NAME, nodeName)
                .remove(ElectricWidgetProvider.KEY_KWH)
                .remove(ElectricWidgetProvider.KEY_UPDATED)
                .remove(ElectricWidgetProvider.KEY_ERROR)
                .apply();
        sendRefresh();
        Toast.makeText(this, auto ? "已自动保存，正在刷新…" : "已保存，正在刷新…", Toast.LENGTH_SHORT).show();
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                updateCurrent();
            }
        }, 2500);
    }

    private void updateCurrent() {
        SharedPreferences sp = getSharedPreferences(ElectricWidgetProvider.PREFS, MODE_PRIVATE);
        String nodeId = sp.getString(ElectricWidgetProvider.KEY_NODE_ID, "");
        if (nodeId == null || nodeId.length() == 0) {
            tvHeroValue.setText("--");
            tvHeroSub.setText("还没有设置宿舍，请在下方选择");
            return;
        }
        String name = sp.getString(ElectricWidgetProvider.KEY_NODE_NAME, "");
        String kwh = sp.getString(ElectricWidgetProvider.KEY_KWH, null);
        long updated = sp.getLong(ElectricWidgetProvider.KEY_UPDATED, 0L);
        String error = sp.getString(ElectricWidgetProvider.KEY_ERROR, "");

        tvHeroValue.setText(kwh == null ? "--" : ElectricWidgetProvider.formatKwh(kwh));

        StringBuilder sb = new StringBuilder();
        sb.append(name.length() == 0 ? nodeId : name);
        if (updated > 0L) {
            SimpleDateFormat fmt = new SimpleDateFormat("MM-dd HH:mm", Locale.CHINA);
            fmt.setTimeZone(TimeZone.getTimeZone("Asia/Shanghai"));
            sb.append("  ·  更新于 ").append(fmt.format(new Date(updated)));
        }
        if (error != null && error.length() > 0) {
            sb.append("  ·  最近一次更新失败");
        } else if (kwh == null) {
            sb.append("  ·  暂无电量数据");
        }
        tvHeroSub.setText(sb.toString());
    }

    private void restoreSaved() {
        SharedPreferences sp = getSharedPreferences(ElectricWidgetProvider.PREFS, MODE_PRIVATE);
        String nodeId = sp.getString(ElectricWidgetProvider.KEY_NODE_ID, "");
        String itemNum = sp.getString(ElectricWidgetProvider.KEY_ITEM_NUM, "30");
        if (nodeId == null || nodeId.length() == 0) {
            return;
        }
        int idx = -1;
        for (int i = 0; i < AREA_ITEM.length; i++) {
            if (AREA_ITEM[i].equals(itemNum)) {
                idx = i;
                break;
            }
        }
        if (idx < 0) {
            return;
        }
        final String[] ids = nodeId.split(",");
        if (ids.length < 4) {
            return;
        }
        final int savedArea = idx;
        areaIndex = savedArea;
        generation++;
        final int myGen = generation;
        restoring = true;
        setStatus("正在恢复宿舍选项…");

        final String item = AREA_ITEM[savedArea];
        final String app = AREA_APP[savedArea];
        final String treeName = AREA_TREE_NAME[savedArea];

        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    List<Api.Node> lv1 = Api.getLevel(item, app, 1, "");
                    Api.Node root = null;
                    for (Api.Node n : lv1) {
                        if (n.id.equals(ids[0]) || n.name.equals(treeName)) {
                            root = n;
                            break;
                        }
                    }
                    if (root == null) {
                        throw new IllegalStateException("未找到校区");
                    }
                    final List<Api.Node> lv2 = Api.getLevel(item, app, 2, root.id);
                    Api.Node b = findById(lv2, ids[1]);
                    if (b == null) {
                        throw new IllegalStateException("未找到楼栋");
                    }
                    final List<Api.Node> lv3 = Api.getLevel(item, app, 3, root.id + "," + b.id);
                    Api.Node f = findById(lv3, ids[2]);
                    if (f == null) {
                        throw new IllegalStateException("未找到楼层");
                    }
                    final List<Api.Node> lv4 = Api.getLevel(item, app, 4, root.id + "," + b.id + "," + f.id);
                    Api.Node r = findById(lv4, ids[3]);
                    if (r == null) {
                        throw new IllegalStateException("未找到房间");
                    }
                    final Api.Node bFinal = b;
                    final Api.Node fFinal = f;
                    final Api.Node rFinal = r;
                    final String rootIdFinal = root.id;
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            if (myGen != generation) {
                                return;
                            }
                            rootId = rootIdFinal;
                            chosenIds[0] = rootIdFinal;
                            chosenNames[0] = AREA_NAMES[savedArea];
                            buildingNodes = lv2;
                            floorNodes = lv3;
                            roomNodes = lv4;
                            chosenIds[1] = bFinal.id;
                            chosenNames[1] = bFinal.name;
                            chosenIds[2] = fFinal.id;
                            chosenNames[2] = fFinal.name;
                            chosenIds[3] = rFinal.id;
                            chosenNames[3] = rFinal.name;
                            updateValueTexts();
                            setStatus("已选择：" + displayPath());
                            handler.postDelayed(new Runnable() {
                                @Override
                                public void run() {
                                    restoring = false;
                                }
                            }, 600);
                        }
                    });
                } catch (final Exception e) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            if (myGen == generation) {
                                restoring = false;
                                setStatus("恢复宿舍选项失败，请重新选择");
                            }
                        }
                    });
                }
            }
        }).start();
    }

    private static Api.Node findById(List<Api.Node> nodes, String id) {
        if (id == null) {
            return null;
        }
        for (Api.Node n : nodes) {
            if (n.id.equals(id)) {
                return n;
            }
        }
        return null;
    }

    private static int indexOfId(List<Api.Node> nodes, String id) {
        if (nodes == null || id == null) {
            return -1;
        }
        for (int i = 0; i < nodes.size(); i++) {
            if (nodes.get(i).id.equals(id)) {
                return i;
            }
        }
        return -1;
    }

    private void sendRefresh() {
        Intent intent = new Intent(this, ElectricWidgetProvider.class);
        intent.setAction(ElectricWidgetProvider.ACTION_REFRESH);
        sendBroadcast(intent);
    }

    private void requestPinWidget() {
        AppWidgetManager manager = AppWidgetManager.getInstance(this);
        ComponentName provider = new ComponentName(this, ElectricWidgetProvider.class);
        if (manager.isRequestPinAppWidgetSupported()) {
            boolean requested = manager.requestPinAppWidget(provider, null, null);
            if (!requested) {
                Toast.makeText(this, "请在桌面空白处添加「南师大电费」小组件", Toast.LENGTH_LONG).show();
            }
        } else {
            Toast.makeText(this, "当前桌面不支持一键添加，请在桌面长按后选择小组件", Toast.LENGTH_LONG).show();
        }
    }
}
