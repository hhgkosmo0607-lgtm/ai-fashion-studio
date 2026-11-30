package com.aifashion.platform.web;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * The web app routes on the client; a reload or a shared link on a deep path must still get index.html.
 */
@Controller
class SpaController {

	@GetMapping({ "/wardrobe", "/lookbooks", "/lookbooks/**", "/explainers", "/explainers/**" })
	String index() {
		return "forward:/index.html";
	}

}
