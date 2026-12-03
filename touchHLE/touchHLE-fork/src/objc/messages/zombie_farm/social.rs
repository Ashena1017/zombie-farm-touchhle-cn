/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this file,
 * You can obtain one at https://mozilla.org/MPL/2.0/. */
//! The original SocialMenu with its offline Zombie Tag action.

use super::{
    zombie_farm_get_gui_layer, zombie_farm_object_class_name, zombie_farm_read_object_ivar,
};
use crate::frameworks::core_graphics::{CGPoint, CGRect, CGSize};
use crate::frameworks::foundation::ns_string;
use crate::frameworks::uikit::ui_font::{UILineBreakModeWordWrap, UITextAlignmentCenter};
use crate::frameworks::uikit::ui_view::ui_control::{
    ui_button::UIButtonTypeCustom, UIControlEventTouchUpInside, UIControlStateNormal,
};
use crate::objc::{id, nil, release};
use crate::zfr_integrity::PROJECT_URL;
use crate::{msg, msg_class, Environment};

const START: &str = "_touchHLE_startLocalZombieTag:";
const STATUS: i32 = 0x5a465311;
const PLAY: i32 = 0x5a465312;
const COMMUNITY_NOTICE: i32 = 0x5a465313;

pub(super) fn needs_pre_dispatch(s: &str) -> bool {
    matches!(
        s,
        "setIsTouchEnabled:"
            | "showSocialMenu"
            | "dismissMenu"
            | "friendsButtonPressed"
            | "giftsButtonPressed"
            | "eventsButtonPressed"
            | "accountsButtonPressed"
            | START
    )
}

pub(super) fn pre_dispatch(env: &mut Environment, receiver: id, s: &str) -> bool {
    if !needs_pre_dispatch(s)
        || env.bundle.bundle_identifier() != "com.playforge.ZombieFarm.ZFR"
        || env.bundle.bundle_version() != "1.0"
    {
        return false;
    }
    if s == "setIsTouchEnabled:" {
        if env.cpu.regs()[2] != 0 && zombie_farm_object_class_name(env, receiver) == Some("CCMenu") {
            let gui = zombie_farm_read_object_ivar(env, receiver, "parent_").unwrap_or(nil);
            if zombie_farm_object_class_name(env, gui) == Some("ZFGuiLayer")
                && zombie_farm_read_object_ivar(env, gui, "socialMenu") == Some(receiver)
                && has_local_tag(env)
            {
                // The offline guest can call its layout routine directly. Its
                // final message enables this menu after overwriting both the
                // original Cocos placement and the menu item's hit geometry.
                let regs = *env.cpu.regs();
                let item: id = msg![env; receiver getChildByTag:41_i32];
                let anchor = CGPoint { x: 0.0, y: -0.8 };
                let position = CGPoint { x: 0.0, y: -45.0 };
                // These are the logical coordinates from ZFGuiLayer.init.
                let _: () = msg![env; item setAnchorPoint:anchor];
                let _: () = msg![env; receiver setPosition:position];
                env.cpu.regs_mut().copy_from_slice(&regs);
            }
        }
        return false;
    }
    if !has_local_tag(env) {
        return false;
    }
    match (s, zombie_farm_object_class_name(env, receiver)) {
        ("showSocialMenu", Some("ZFGuiLayer")) => open(env, receiver),
        (s, Some("SocialMenu")) => {
            let regs = *env.cpu.regs();
            let view: id = msg![env; receiver view];
            let marker: id = msg![env; view viewWithTag:STATUS];
            let parent: id = msg![env; view superview];
            if marker == nil || parent == nil {
                env.cpu.regs_mut().copy_from_slice(&regs);
                return false;
            }
            if s == START || s == "dismissMenu" {
                let _: () = msg![env; view removeFromSuperview];
                if let Some(gui) = zombie_farm_get_gui_layer(env) {
                    let _: () = msg![env; gui enableMenus];
                    if s == START {
                        let tools: id = msg![env; gui toolsLayer];
                        let _: () = msg![env; tools startTag:nil];
                    }
                }
            } else {
                select_tab(env, receiver, s);
            }
        }
        _ => return false,
    }
    env.cpu.regs_mut()[0] = 0;
    true
}

fn has_local_tag(env: &Environment) -> bool {
    env.fs.is_file(&env.bundle.bundle_path().join("tagpillUp.png"))
}

fn open(env: &mut Environment, gui: id) {
    let menu: id = msg_class![env; SocialMenu socialMenu];
    let view: id = msg![env; menu view];
    let parent: id = msg![env; view superview];
    if menu == nil || view == nil || parent != nil {
        return;
    }
    let alert: bool = msg![env; gui isAlertWindowOpen];
    if alert {
        return;
    }
    let app: id = msg_class![env; UIApplication sharedApplication];
    let delegate: id = msg![env; app delegate];
    let window: id = msg![env; delegate window];
    if window == nil {
        return;
    }

    let tools: id = msg![env; gui toolsLayer];
    let _: () = msg![env; tools closeMenuMenu];
    let _: () = msg![env; gui removeToolTip];
    let _: () = msg![env; gui disableMenus];
    // openMenu normally starts profile synchronization and the online
    // tutorial after building the original panel. Only build its controls.
    let existing: id = msg![env; view viewWithTag:STATUS];
    if existing == nil {
        let _: () = msg![env; menu initElements];
    }
    let background = zombie_farm_read_object_ivar(env, menu, "backgroundImageView").unwrap_or(nil);
    if background == nil {
        let _: () = msg![env; gui enableMenus];
        return;
    }
    let _: () = msg![env; background setUserInteractionEnabled:true];
    let bounds: CGRect = msg![env; background bounds];
    if existing == nil {
        let w = bounds.size.width;
        let notice_offset = 95.0;
        let notice_height = 128.0;
        let content_y = (bounds.size.height - notice_offset - notice_height) / 2.0;
        let status: id = msg_class![env; UILabel alloc];
        let frame = CGRect {
            origin: CGPoint {
                x: 8.0,
                y: content_y,
            },
            size: CGSize {
                width: w - 16.0,
                height: 34.0,
            },
        };
        let status: id = msg![env; status initWithFrame:frame];
        let font: id = msg_class![env; UIFont boldSystemFontOfSize:17.0_f32];
        let white: id = msg_class![env; UIColor whiteColor];
        let clear: id = msg_class![env; UIColor clearColor];
        let _: () = msg![env; status setFont:font];
        let _: () = msg![env; status setTextColor:white];
        let _: () = msg![env; status setBackgroundColor:clear];
        let _: () = msg![env; status setTextAlignment:UITextAlignmentCenter];
        let _: () = msg![env; status setTag:STATUS];
        let _: () = msg![env; background addSubview:status];
        release(env, status);

        let notice: id = msg_class![env; UILabel alloc];
        let frame = CGRect {
            origin: CGPoint {
                x: 8.0,
                y: content_y + notice_offset,
            },
            size: CGSize {
                width: w - 16.0,
                height: notice_height,
            },
        };
        let notice: id = msg![env; notice initWithFrame:frame];
        let font: id = msg_class![env; UIFont systemFontOfSize:20.0_f32];
        // Keep the repository name together on the narrow original side panel.
        let address = PROJECT_URL.strip_prefix("https://").unwrap_or(PROJECT_URL);
        let url = match address.rsplit_once('/') {
            Some((owner, repo)) => format!("{owner}/\n{repo}"),
            None => address.to_owned(),
        };
        let text = ns_string::from_rust_string(env, format!(
            "中文整合版由社区独立维护\n免费开源，请勿购买。\n{url}\nQQ 交流群 1185712984"
        ));
        let _: () = msg![env; notice setFont:font];
        let _: () = msg![env; notice setTextColor:white];
        let _: () = msg![env; notice setTextAlignment:UITextAlignmentCenter];
        let _: () = msg![env; notice setNumberOfLines:0_i32];
        let _: () = msg![env; notice setLineBreakMode:UILineBreakModeWordWrap];
        let _: () = msg![env; notice setBackgroundColor:clear];
        let _: () = msg![env; notice setText:text];
        let _: () = msg![env; notice setTag:COMMUNITY_NOTICE];
        let _: () = msg![env; background addSubview:notice];
        release(env, text);
        release(env, notice);

        let play: id = msg_class![env; UIButton buttonWithType:UIButtonTypeCustom];
        let frame = CGRect {
            origin: CGPoint {
                x: (w - 136.0) / 2.0,
                y: content_y + 39.0,
            },
            size: CGSize {
                width: 136.0,
                height: 44.0,
            },
        };
        let _: () = msg![env; play setFrame:frame];
        for (state, asset) in [(0u32, "tagpillUp.png"), (1u32, "tagpillDn.png")] {
            let name = ns_string::get_static_str(env, asset);
            let image: id = msg_class![env; UIImage imageNamed:name];
            let _: () = msg![env; play setBackgroundImage:image forState:state];
        }
        let title = ns_string::get_static_str(env, "抓僵尸");
        let _: () = msg![env; play setTitle:title forState:UIControlStateNormal];
        let _: () = msg![env; play setTitleColor:white forState:UIControlStateNormal];
        let action = env
            .objc
            .register_host_selector(START.to_owned(), &mut env.mem);
        let _: () = msg![env; play addTarget:menu action:action forControlEvents:UIControlEventTouchUpInside];
        let _: () = msg![env; play setTag:PLAY];
        let _: () = msg![env; background addSubview:play];
    }
    // SocialMenu.init positions this view above the screen. The original
    // networked openMenu animates it into place only after choosing a tab.
    let viewport: CGRect = msg![env; window bounds];
    let _: () = msg![env; view setFrame:viewport];
    let _: () = msg![env; window addSubview:view];
    select_tab(env, menu, "friendsButtonPressed");
    log!("ZombieFarm: opened the original social menu with local Zombie Tag");
}

fn select_tab(env: &mut Environment, menu: id, action: &str) {
    let (selected, message) = match action {
        "giftsButtonPressed" => ("gifts", "原作已停服，无法收发礼物。"),
        "eventsButtonPressed" => ("events", "原作已停服，无法获取动态。"),
        "accountsButtonPressed" => ("account", "原作已停服，无法登录账号。"),
        _ => ("friends", "原作已停服，无法获取邻居列表。"),
    };
    let white: id = msg_class![env; UIColor whiteColor];
    let dark: id = msg_class![env; UIColor blackColor];
    for (name, label_name) in [
        ("friends", "friendLabel"),
        ("gifts", "giftsLabel"),
        ("events", "eventsLabel"),
        ("account", "accountsLabel"),
    ] {
        let tab = zombie_farm_read_object_ivar(env, menu, name).unwrap_or(nil);
        let label = zombie_farm_read_object_ivar(env, menu, label_name).unwrap_or(nil);
        let active = name == selected;
        let _: () = msg![env; tab setSelected:active];
        let bounds: CGRect = msg![env; tab bounds];
        let _: () = msg![env; label setFrame:bounds];
        let _: () = msg![env; label setTextAlignment:UITextAlignmentCenter];
        let color = if active { white } else { dark };
        let _: () = msg![env; label setTextColor:color];
    }
    let view: id = msg![env; menu view];
    let label: id = msg![env; view viewWithTag:STATUS];
    let text = ns_string::get_static_str(env, message);
    let _: () = msg![env; label setText:text];
    let play: id = msg![env; view viewWithTag:PLAY];
    let _: () = msg![env; play setHidden:(selected != "friends")];
    let notice: id = msg![env; view viewWithTag:COMMUNITY_NOTICE];
    let _: () = msg![env; notice setHidden:(selected != "friends")];
}
