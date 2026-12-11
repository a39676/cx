package demo.tool.taobao.service.impl;

import java.io.BufferedReader;
import java.io.StringReader;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.ModelAndView;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import auxiliaryCommon.pojo.result.CommonResult;
import demo.common.service.CommonService;
import demo.geographical.mapper.InternationalDialingCodeMapper;
import demo.geographical.pojo.po.GeographicalArea;
import demo.geographical.pojo.po.InternationalDialingCode;
import demo.geographical.pojo.po.InternationalDialingCodeExample;
import demo.geographical.service.GeographicalService;
import demo.tool.taobao.mapper.TaobaoOfferFromDownstreamBuyerMapper;
import demo.tool.taobao.mapper.TaobaoOfferToSupplierMapper;
import demo.tool.taobao.mapper.TaobaoRefundOrderFromDownstreamBuyerMapper;
import demo.tool.taobao.mapper.TaobaoUpstreamSupplierMapper;
import demo.tool.taobao.pojo.bo.TaobaoAddOfferFromDownstreamBuyerBO;
import demo.tool.taobao.pojo.dto.TaobaoAddOfferFromDownstreamBuyerDTO;
import demo.tool.taobao.pojo.dto.TaobaoAddOfferToSupplierDTO;
import demo.tool.taobao.pojo.dto.TaobaoOfferStatisticsQueryDTO;
import demo.tool.taobao.pojo.dto.TaobaoRefundOrderFromDownstreamBuyerDTO;
import demo.tool.taobao.pojo.po.TaobaoOfferFromDownstreamBuyer;
import demo.tool.taobao.pojo.po.TaobaoOfferFromDownstreamBuyerExample;
import demo.tool.taobao.pojo.po.TaobaoOfferFromDownstreamBuyerExample.Criteria;
import demo.tool.taobao.pojo.po.TaobaoOfferToSupplier;
import demo.tool.taobao.pojo.po.TaobaoOfferToSupplierExample;
import demo.tool.taobao.pojo.po.TaobaoRefundOrderFromDownstreamBuyer;
import demo.tool.taobao.pojo.po.TaobaoRefundOrderFromDownstreamBuyerExample;
import demo.tool.taobao.pojo.po.TaobaoUpstreamSupplier;
import demo.tool.taobao.pojo.po.TaobaoUpstreamSupplierExample;
import demo.tool.taobao.pojo.result.TaobaoAddOfferFromDownstreamBuyerResult;
import demo.tool.taobao.pojo.result.TaobaoOfferStatisticsResult;
import demo.tool.taobao.pojo.vo.TaobaoOfferFromDownstreamBuyerVO;
import demo.tool.taobao.pojo.vo.TaobaoOfferStatisticsRowVO;
import demo.tool.taobao.pojo.vo.TaobaoOfferToSupplierVO;
import demo.tool.taobao.pojo.vo.TaobaoRefundSubOrderVO;
import demo.tool.taobao.service.TaobaoOfferRecordService;
import net.sf.json.JSONArray;
import net.sf.json.JSONObject;
import toolPack.dateTimeHandle.LocalDateTimeHandler;

@Service
public class TaobaoOfferRecordServiceImpl extends CommonService implements TaobaoOfferRecordService {

	@Autowired
	private TaobaoOfferFromDownstreamBuyerMapper offerFromDownstreamBuyerMapper;
	@Autowired
	private TaobaoUpstreamSupplierMapper supplierMapper;
	@Autowired
	private GeographicalService geographicalService;
	@Autowired
	private InternationalDialingCodeMapper internationalDialingCodeMapper;
	@Autowired
	private TaobaoOfferToSupplierMapper offerToSupplierMapper;
	@Autowired
	private TaobaoRefundOrderFromDownstreamBuyerMapper refundOrderFromDownstreamBuyerMapper;

	@Override
	public ModelAndView offerRecordView() {
		ModelAndView view = new ModelAndView("toolJSP/taobao/taobaoOfferRecord");
		view.addObject("title", "TaobaoOfferRecord");
		TaobaoUpstreamSupplierExample supplierExample = new TaobaoUpstreamSupplierExample();
		supplierExample.createCriteria().andIsDeleteEqualTo(false);
		List<TaobaoUpstreamSupplier> supplierList = supplierMapper.selectByExample(supplierExample);
		supplierList = supplierList.stream().sorted(
				Comparator.comparing(TaobaoUpstreamSupplier::getHeat, Comparator.nullsLast(Comparator.reverseOrder())))
				.collect(Collectors.toList());
		view.addObject("supplierList", supplierList);
		InternationalDialingCodeExample internationalDialingCodeExample = new InternationalDialingCodeExample();
		internationalDialingCodeExample.createCriteria().andIdIsNotNull();
		List<InternationalDialingCode> internationalDialingCodeList = internationalDialingCodeMapper
				.selectByExample(internationalDialingCodeExample);
		view.addObject("internationalDialingCodeList", internationalDialingCodeList);
		view.addObject("startDate", LocalDateTimeHandler.dateToStr(LocalDateTime.now().minusMonths(1L), "yyyy-MM-dd"));
		return view;
	}

	@Override
	public TaobaoAddOfferFromDownstreamBuyerResult addNewOfferFromDownstreamBuyer(
			TaobaoAddOfferFromDownstreamBuyerDTO dto) {
		TaobaoAddOfferFromDownstreamBuyerResult r = new TaobaoAddOfferFromDownstreamBuyerResult();
		JSONObject json = downstreamBuyerOfferStrToJson(dto.getOfferRawText());
		if (json == null || json.keySet().size() < 1) {
			r.setMessage("Offer raw text format error");
			return r;
		}
		r.setOrderJsonStr(json.toString());
		JSONArray productJsonArray = json.getJSONArray("商品列表");
		r.setProductCommdityIdSet(new HashSet<>());
		for (int i = 0; i < productJsonArray.size(); i++) {
			r.getProductCommdityIdSet().add(productJsonArray.getJSONObject(i).getString("商品ID"));
		}

		TaobaoAddOfferFromDownstreamBuyerBO bo = new TaobaoAddOfferFromDownstreamBuyerBO();
		try {
			bo.setAddressInfo(json.getString("收货地址"));
			bo.setAfterTransitRegionId(dto.getInternationalNum());
			bo.setAmount(new BigDecimal(json.getString("订单总付款")));
			bo.setBuyerWangWangName(json.getString("买家旺旺"));
			bo.setIdOutsource(Long.parseLong(json.getString("订单编号")));
			bo.setPackageReceiverName(json.getString("收货姓名"));
			bo.setPhone(json.getString("收货电话"));
			bo.setOrderCreateTime(LocalDateTimeHandler.stringToLocalDateTimeUnkonwFormat(json.getString("下单时间")));
			bo.setPaymentTime(LocalDateTimeHandler.stringToLocalDateTimeUnkonwFormat(json.getString("付款时间")));
			if (json.containsKey("买家备注")) {
				bo.setRemark(json.getString("买家备注"));
			}
		} catch (Exception e) {
			e.printStackTrace();
			r.setMessage("Raw text error");
			return r;
		}

		if (bo.getIdOutsource() == null) {
			r.setMessage("Need order id");
			return r;
		}
		if (bo.getAmount() == null || bo.getAmount().compareTo(BigDecimal.ZERO) < 0) {
			r.setMessage("Order amount error");
			return r;
		}
		if (StringUtils.isBlank(bo.getAddressInfo())) {
			r.setMessage("Order info error");
			return r;
		}
		String addressInfo = bo.getAddressInfo();
//		if (hasAtLeastTwoCommas(info)) {
//			r.setMessage("Order info format error");
//			return r;
//		}
		int spaceIndex = addressInfo.indexOf(" ");
		String provinceStr = addressInfo.substring(0, spaceIndex);
		addressInfo = addressInfo.substring(spaceIndex + 1);
		GeographicalArea province = geographicalService.findGeographical(provinceStr);

		spaceIndex = addressInfo.indexOf(" ");
		String cityStr = addressInfo.substring(0, spaceIndex);
		addressInfo = addressInfo.substring(spaceIndex + 1);
		GeographicalArea city = geographicalService.findGeographical(cityStr);
		if (city == null) {
			cityStr = addressInfo.substring(0, spaceIndex);
			addressInfo = addressInfo.substring(spaceIndex + 1);
			city = geographicalService.findGeographical(cityStr);
		}
		if (city == null) {
			city = new GeographicalArea();
			city.setAreaName("Unknow");
			city.setId(-1L);
		}

		TaobaoOfferFromDownstreamBuyer po = new TaobaoOfferFromDownstreamBuyer();
		po.setId(snowFlake.getNextId());
		po.setIdOutsource(bo.getIdOutsource());
		po.setAmount(bo.getAmount());
		po.setAddress(bo.getAddressInfo());
		po.setPhone(bo.getPhone());
		po.setNickname(bo.getBuyerWangWangName());
		po.setPackageReceiverName(bo.getPackageReceiverName());
		po.setOrderCreateTime(bo.getOrderCreateTime());
		po.setOrderPaymentTime(bo.getPaymentTime());
		po.setRegionId1(province.getId().intValue());
		po.setRegionId2(city.getId().intValue());
		po.setAfterTransitRegionId(bo.getAfterTransitRegionId());
		po.setRemark(bo.getRemark());
		offerFromDownstreamBuyerMapper.insertSelective(po);

		r.setBuyerOrderID(bo.getIdOutsource());
		r.setReceiverFullInfo(bo.getPackageReceiverName() + ", " + bo.getPhone() + ", " + bo.getAddressInfo());
		r.setIsSuccess();
		return r;
	}

	@SuppressWarnings("unused")
	private boolean hasAtLeastTwoCommas(String str) {
		int firstIndex = str.indexOf("，");
		// 如果连第一个都没找到，或者第一个已经是最后一个字符（后面没有空间放第二个），则返回false
		if (firstIndex == -1)
			return false;

		// 从第一个逗号的下一个位置开始查找第二个逗号
		int secondIndex = str.indexOf("，", firstIndex + 1);

		return secondIndex != -1;
	}

	private JSONObject downstreamBuyerOfferStrToJson(String rawText) {
		try {
			ObjectMapper mapper = new ObjectMapper();
			ObjectNode root = mapper.createObjectNode();
			List<ObjectNode> itemList = new ArrayList<>();
			ObjectNode currentItem = null;

			BufferedReader reader = new BufferedReader(new StringReader(rawText));
			String line;

			// 1. 逐行解析文本
			while ((line = reader.readLine()) != null) {
				line = line.trim();
				if (line.isEmpty())
					continue;

				String[] parts = line.split("[:：]", 2);
				if (parts.length < 2)
					continue;

				String key = parts[0].trim();
				String value = parts[1].trim();

				switch (key) {
				case "商品总数量" -> root.put(key, Integer.parseInt(value));
				case "订单总付款" -> root.put(key, Double.parseDouble(value));
				case "订单编号", "下单时间", "付款时间", "买家旺旺", "收货姓名", "收货电话", "收货地址", "买家备注" -> root.put(key, value);

				case "商品标题" -> {
					currentItem = mapper.createObjectNode();
					currentItem.put(key, value);
					itemList.add(currentItem);
				}
				case "商品数量" -> {
					if (currentItem != null)
						currentItem.put(key, Integer.parseInt(value));
				}
				case "商品ID", "商品规格sku" -> {
					if (currentItem != null)
						currentItem.put(key, value);
				}
				}
			}

			// 2. 优先按商品ID排序，其次按商品规格sku排序（使用 path 防止字段缺失时报错）
			itemList.sort(Comparator.comparing((ObjectNode item) -> item.path("商品ID").asText())
					.thenComparing(item -> item.path("商品规格sku").asText()));

			// 3. 将排序后的 List 转为 ArrayNode 添加回根节点
			ArrayNode sortedItems = mapper.createArrayNode();
			sortedItems.addAll(itemList);
			root.set("商品列表", sortedItems);

			// 4. 格式化输出 JSON
			String jsonStr = mapper.writerWithDefaultPrettyPrinter().writeValueAsString(root);
			JSONObject json = JSONObject.fromObject(jsonStr);
			return json;

		} catch (Exception e) {
			e.printStackTrace();
			return new JSONObject();
		}
	}

	@Override
	public CommonResult addNewOfferToSupplier(TaobaoAddOfferToSupplierDTO dto) {
		CommonResult r = new CommonResult();

		TaobaoOfferToSupplier po = new TaobaoOfferToSupplier();
		po.setId(snowFlake.getNextId());
		po.setDownstreamBuyerOfferId(dto.getDownstreamBuyerOrderId());
		po.setSupplierOfferId(dto.getSupplierOrderId());
		po.setAmount(dto.getAmount());
		po.setRemark(dto.getRemark());

		TaobaoUpstreamSupplier merchant = supplierMapper.selectByPrimaryKey(dto.getMerchantID());
		if (merchant != null) {
			po.setMerchantId(merchant.getId());
		}
		offerToSupplierMapper.insertSelective(po);

		TaobaoUpstreamSupplier supplier = supplierMapper.selectByPrimaryKey(dto.getMerchantID());
		if (supplier != null) {
			supplier.setHeat(supplier.getHeat() + 1);
			supplierMapper.updateByPrimaryKeySelective(supplier);
		}

		r.setIsSuccess();
		return r;
	}

	@Override
	public TaobaoOfferStatisticsResult taobaoOfferStatistics(TaobaoOfferStatisticsQueryDTO dto) {
		TaobaoOfferStatisticsResult r = new TaobaoOfferStatisticsResult();
		LocalDateTime now = LocalDateTime.now();
		LocalDateTime startTime = null;
		LocalDateTime endTime = null;
		try {
			startTime = LocalDateTimeHandler.stringToLocalDateTimeUnkonwFormat(dto.getStartTimeStr());
		} catch (Exception e) {
		}
		if (startTime == null) {
			startTime = now.minusMonths(1L).withHour(0).withMinute(0).withSecond(0).withNano(0);
		}
		try {
			endTime = LocalDateTimeHandler.stringToLocalDateTimeUnkonwFormat(dto.getEndTimeStr());
			endTime = endTime.plusDays(1L).withHour(0).withMinute(0).withSecond(0).withNano(0);
		} catch (Exception e) {
			endTime = now.plusDays(1L).withHour(0).withMinute(0).withSecond(0).withNano(0);
		}
		TaobaoOfferFromDownstreamBuyerExample buyerOrderExample = new TaobaoOfferFromDownstreamBuyerExample();
		Criteria criteria = buyerOrderExample.createCriteria();
		criteria.andOrderPaymentTimeGreaterThanOrEqualTo(startTime).andOrderPaymentTimeLessThan(endTime)
				.andIsDeleteEqualTo(false);
		if (StringUtils.isNotBlank(dto.getBuyerOrderId())) {
			try {
				Long buyerOrderId = Long.parseLong(dto.getBuyerOrderId());
				criteria.andIdOutsourceEqualTo(buyerOrderId);
			} catch (Exception e) {
				e.printStackTrace();
			}
		}
		List<TaobaoOfferFromDownstreamBuyer> buyerOrderList = offerFromDownstreamBuyerMapper
				.selectByExample(buyerOrderExample);
		if (buyerOrderList == null || buyerOrderList.size() < 1) {
			r.setMessage("Can NOT find any data");
			return r;
		}

		List<Long> buyerOrderIdList = new ArrayList<>();
		Map<Long, TaobaoOfferFromDownstreamBuyer> buyerOrderMap = new HashMap<>();
		for (int i = 0; i < buyerOrderList.size(); i++) {
			buyerOrderIdList.add(buyerOrderList.get(i).getIdOutsource());
			buyerOrderMap.put(buyerOrderList.get(i).getIdOutsource(), buyerOrderList.get(i));
		}

		List<TaobaoOfferStatisticsRowVO> statisticsList = new ArrayList<>();

		for (int buyerOrderIndex = 0; buyerOrderIndex < buyerOrderList.size(); buyerOrderIndex++) {
			TaobaoOfferFromDownstreamBuyer buyerOrder = buyerOrderList.get(buyerOrderIndex);
			TaobaoOfferStatisticsRowVO rowVO = new TaobaoOfferStatisticsRowVO();
			TaobaoOfferFromDownstreamBuyerVO buyerOrderVO = buyerOrderPoToVo(buyerOrder);
			rowVO.setBuyerOrderVO(buyerOrderVO);
			statisticsList.add(rowVO);
		}

		// 填入供应商订单数据
		statisticsList = fillSupplierOrders(statisticsList, buyerOrderIdList);
		// 填入下游买家退款订单数据
		statisticsList = fillRefundOrders(statisticsList, buyerOrderIdList);

		// 最后再计算, 未补充退款订单金额数据
		BigDecimal totalBuyerOrderAmount = BigDecimal.ZERO;
		BigDecimal totalSupplierOrderAmount = BigDecimal.ZERO;
		BigDecimal totalProfit = BigDecimal.ZERO;
		BigDecimal totalDownstreamBuyerRefundAmount = BigDecimal.ZERO;
		for (int i = 0; i < statisticsList.size(); i++) {
			TaobaoOfferStatisticsRowVO rowVO = statisticsList.get(i);
			rowVO.setProfit(rowVO.getBuyerOrderVO().getAmount().subtract(rowVO.getTotalRefundAmount())
					.subtract(rowVO.getTotalSupplierOrderAmount()));
			totalBuyerOrderAmount = totalBuyerOrderAmount.add(rowVO.getBuyerOrderVO().getAmount());
			totalSupplierOrderAmount = totalSupplierOrderAmount.add(rowVO.getTotalSupplierOrderAmount());
			totalDownstreamBuyerRefundAmount = totalDownstreamBuyerRefundAmount.add(rowVO.getTotalRefundAmount());
		}
		totalProfit = totalBuyerOrderAmount.subtract(totalSupplierOrderAmount)
				.subtract(totalDownstreamBuyerRefundAmount);

		// 按付款时间排序
		statisticsList.sort(Comparator.comparing(
				vo -> vo.getBuyerOrderVO() != null ? vo.getBuyerOrderVO().getOrderPaymentTime() : null,
				Comparator.nullsLast(Comparator.naturalOrder()) // 空值排在最后；若想排在最前可换成 nullsFirst
		));
		r.setStatisticsList(statisticsList);

		// ==================== 修改后：按日统计盈利逻辑（含无数据补0） ====================
		List<demo.tool.taobao.pojo.vo.TaobaoOfferDailyStatisticsVO> dailyStatisticsList = new ArrayList<>();

		// 1. 先按日分组已有数据
		Map<java.time.LocalDate, List<TaobaoOfferStatisticsRowVO>> dailyGroupMap = statisticsList.stream()
				.filter(row -> row.getBuyerOrderVO() != null && row.getBuyerOrderVO().getOrderPaymentTime() != null)
				.collect(Collectors.groupingBy(row -> row.getBuyerOrderVO().getOrderPaymentTime().toLocalDate()));

		// 2. 以查询的起始日期(startTime)到结束日期(endTime)按天连续循环，确保每一天都被遍历到
		java.time.LocalDate currentDay = startTime.toLocalDate();
		java.time.LocalDate endDay = endTime.toLocalDate(); // 注意 endTime 在前面逻辑中已经加了 1
															// 天，这里如果希望包含最后一天，可根据实际需要调整，通常用isBefore或isEqual控制

		while (!currentDay.isAfter(endDay.minusDays(1L))) { // 循环直到结束日期的前一天
			List<TaobaoOfferStatisticsRowVO> dayRows = dailyGroupMap.get(currentDay);

			BigDecimal dayBuyerAmount = BigDecimal.ZERO;
			BigDecimal daySupplierAmount = BigDecimal.ZERO;
			BigDecimal dayRefundAmount = BigDecimal.ZERO;
			BigDecimal dayProfit = BigDecimal.ZERO;

			if (dayRows != null && !dayRows.isEmpty()) {
				for (TaobaoOfferStatisticsRowVO row : dayRows) {
					if (row.getBuyerOrderVO().getAmount() != null) {
						dayBuyerAmount = dayBuyerAmount.add(row.getBuyerOrderVO().getAmount());
					}
					if (row.getTotalSupplierOrderAmount() != null) {
						daySupplierAmount = daySupplierAmount.add(row.getTotalSupplierOrderAmount());
					}
					if (row.getTotalRefundAmount() != null) {
						dayRefundAmount = dayRefundAmount.add(row.getTotalRefundAmount());
					}
					if (row.getProfit() != null) {
						dayProfit = dayProfit.add(row.getProfit());
					}
				}
			}

			// 无论当天是否有数据，都构建一个 VO 对象（无数据时各项金额与盈利均为 0）
			demo.tool.taobao.pojo.vo.TaobaoOfferDailyStatisticsVO dailyVO = new demo.tool.taobao.pojo.vo.TaobaoOfferDailyStatisticsVO();
			dailyVO.setStatisticsDate(currentDay);
			dailyVO.setStatisticsDateStr(LocalDateTimeHandler.dateToStr(currentDay.atTime(0, 0)));
			dailyVO.setBuyerOrderAmount(dayBuyerAmount);
			dailyVO.setSupplierOrderAmount(daySupplierAmount);
			dailyVO.setRefundOrderAmount(dayRefundAmount);
			dailyVO.setProfit(dayProfit);

			dailyStatisticsList.add(dailyVO);

			// 天数自增
			currentDay = currentDay.plusDays(1L);
		}

		// 按照日期先后进行排序
		dailyStatisticsList
				.sort(Comparator.comparing(demo.tool.taobao.pojo.vo.TaobaoOfferDailyStatisticsVO::getStatisticsDate));

		// 将按日统计结果放入返回对象中
		r.setDailyStatisticsList(dailyStatisticsList);

		r.setTotalBuyerOrderAmount(totalBuyerOrderAmount);
		r.setTotalBuyerRefundOrderAmount(totalDownstreamBuyerRefundAmount);
		r.setTotalSupplierOrderAmount(totalSupplierOrderAmount);
		r.setTotalProfit(totalProfit);

		r.setIsSuccess();
		return r;
	}

	private TaobaoOfferFromDownstreamBuyerVO buyerOrderPoToVo(TaobaoOfferFromDownstreamBuyer po) {
		TaobaoOfferFromDownstreamBuyerVO vo = new TaobaoOfferFromDownstreamBuyerVO();
		vo.setAddress(po.getAddress());
		if (po.getAfterTransitRegionId() != null) {
			InternationalDialingCodeExample internationalDialingCodeExample = new InternationalDialingCodeExample();
			internationalDialingCodeExample.createCriteria().andCodeEqualTo(po.getAfterTransitRegionId());
			List<InternationalDialingCode> internationalDialingCodeList = internationalDialingCodeMapper
					.selectByExample(internationalDialingCodeExample);

			vo.setAfterTransitRegionID(po.getAfterTransitRegionId());
			if (internationalDialingCodeList != null && internationalDialingCodeList.size() > 0) {
				vo.setAfterTransitRegionName(internationalDialingCodeList.get(0).getAreaName());
			}
		}
		vo.setAmount(po.getAmount());
		vo.setOrderCreateTime(po.getOrderCreateTime());
		vo.setOrderCreateTimeStr(LocalDateTimeHandler.dateToStr(po.getOrderCreateTime()));
		vo.setOrderPaymentTime(po.getOrderPaymentTime());
		vo.setOrderPaymentTimeStr(LocalDateTimeHandler.dateToStr(po.getOrderPaymentTime()));
		vo.setNickname(po.getNickname());
		vo.setOrderID(po.getIdOutsource());
		vo.setPackageReceiverName(po.getPackageReceiverName());
		vo.setPhone(po.getPhone());
		vo.setRemark(po.getRemark());
		return vo;
	}

	private TaobaoOfferToSupplierVO supplierOrderPoToVo(TaobaoOfferToSupplier po) {
		TaobaoOfferToSupplierVO vo = new TaobaoOfferToSupplierVO();
		vo.setAmount(po.getAmount());
		vo.setOrderID(String.valueOf(po.getSupplierOfferId()));
		vo.setRemark(po.getRemark());
		vo.setSupplierID(String.valueOf(po.getMerchantId()));
		TaobaoUpstreamSupplier supplier = supplierMapper.selectByPrimaryKey(po.getMerchantId());
		if (supplier != null) {
			vo.setSupplierName(supplier.getCommodityName());
		} else {
			vo.setSupplierName("Unname/NotExists");
		}
		return vo;
	}

	@Override
	public CommonResult refundOrderFromDownstreamBuyer(TaobaoRefundOrderFromDownstreamBuyerDTO dto) {
		CommonResult r = new CommonResult();
		if (dto.getAmount() == null || dto.getRefundOrderId() == null || dto.getSourceOrderId() == null) {
			r.setMessage("Parameter null exception");
			return r;
		}
		Long sourceOrderId = dto.getSourceOrderId();
		TaobaoOfferFromDownstreamBuyerExample buyerOrderExample = new TaobaoOfferFromDownstreamBuyerExample();
		buyerOrderExample.createCriteria().andIdOutsourceEqualTo(sourceOrderId);
		List<TaobaoOfferFromDownstreamBuyer> buyerOrderIdList = offerFromDownstreamBuyerMapper
				.selectByExample(buyerOrderExample);
		TaobaoOfferFromDownstreamBuyer buyerOrder = buyerOrderIdList.get(0);
		if (dto.getRefundOrderId() == null) {
			r.setMessage("Refund order id error");
			return r;
		}
		if (buyerOrder == null || buyerOrder.getAmount() == null) {
			r.setMessage("Can NOT found source");
			return r;
		}
		if (dto.getAmount() == null || dto.getAmount().compareTo(BigDecimal.ZERO) < 0
				|| dto.getAmount().compareTo(buyerOrder.getAmount()) > 0) {
			r.setMessage("Refund amount error");
			return r;
		}

		// 2026-10-02 未实现从页面传退款日期, 且重要性不高, 一般误差可以接受, 故允许暂时使用本地时间
		LocalDateTime refundDateTime = null;
		if (StringUtils.isNotBlank(dto.getRefundDateTimeStr())) {
			refundDateTime = LocalDateTimeHandler.stringToLocalDateTimeUnkonwFormat(dto.getRefundDateTimeStr());
		}
		if (refundDateTime == null) {
			refundDateTime = LocalDateTime.now();
		}

		TaobaoRefundOrderFromDownstreamBuyer refundOrder = new TaobaoRefundOrderFromDownstreamBuyer();
		refundOrder.setId(snowFlake.getNextId());
		refundOrder.setAmount(dto.getAmount());
		refundOrder.setRefundOrderId(dto.getRefundOrderId());
		refundOrder.setSourceOrderId(dto.getSourceOrderId());
		refundOrder.setRefundCreateTime(refundDateTime);
		refundOrder.setRegionId1(buyerOrder.getRegionId1());
		refundOrder.setRegionId2(buyerOrder.getRegionId2());
		if (buyerOrder.getAfterTransitRegionId() != null) {
			refundOrder.setAfterTransitRegionId(buyerOrder.getAfterTransitRegionId());
		}
		if (StringUtils.isNotBlank(dto.getRemark())) {
			refundOrder.setRemark(dto.getRemark());
		}
		refundOrderFromDownstreamBuyerMapper.insertSelective(refundOrder);
		r.setIsSuccess();
		return r;
	}

	private List<TaobaoOfferStatisticsRowVO> fillSupplierOrders(List<TaobaoOfferStatisticsRowVO> statisticsList,
			List<Long> buyerOrderIdList) {
		TaobaoOfferToSupplierExample supplierOrderExample = new TaobaoOfferToSupplierExample();
		supplierOrderExample.createCriteria().andDownstreamBuyerOfferIdIn(buyerOrderIdList).andIsDeleteEqualTo(false);
		List<TaobaoOfferToSupplier> supplierOrderList = offerToSupplierMapper.selectByExample(supplierOrderExample);
		Map<Long, List<TaobaoOfferToSupplier>> supplierOrderMap = new HashMap<>();
		for (int i = 0; i < supplierOrderList.size(); i++) {
			TaobaoOfferToSupplier supplierOrder = supplierOrderList.get(i);
			if (!supplierOrderMap.containsKey(supplierOrder.getDownstreamBuyerOfferId())) {
				List<TaobaoOfferToSupplier> orderList = new ArrayList<>();
				orderList.add(supplierOrder);
				supplierOrderMap.put(supplierOrder.getDownstreamBuyerOfferId(), orderList);
			} else {
				supplierOrderMap.get(supplierOrder.getDownstreamBuyerOfferId()).add(supplierOrder);
			}
		}

		for (int statisticsRowIndex = 0; statisticsRowIndex < statisticsList.size(); statisticsRowIndex++) {
			TaobaoOfferStatisticsRowVO rowVO = statisticsList.get(statisticsRowIndex);
			List<TaobaoOfferToSupplierVO> supplierOrderVoList = new ArrayList<>();
			List<TaobaoOfferToSupplier> subSupplierOrderList = supplierOrderMap
					.get(rowVO.getBuyerOrderVO().getOrderID());
			BigDecimal supplierOrderAmountTotal = BigDecimal.ZERO;
			if (subSupplierOrderList != null && subSupplierOrderList.size() > 0) {
				for (int supplierOrderIndex = 0; supplierOrderIndex < subSupplierOrderList
						.size(); supplierOrderIndex++) {
					TaobaoOfferToSupplier supplierOrder = subSupplierOrderList.get(supplierOrderIndex);
					supplierOrderVoList.add(supplierOrderPoToVo(supplierOrder));
					supplierOrderAmountTotal = supplierOrderAmountTotal.add(supplierOrder.getAmount());
				}
				rowVO.setSupplierOrderVoList(supplierOrderVoList);
			}
			rowVO.setTotalSupplierOrderAmount(supplierOrderAmountTotal);
		}
		return statisticsList;
	}

	private TaobaoRefundSubOrderVO refundOrderFromDownstreamBuyerToVo(TaobaoRefundOrderFromDownstreamBuyer po) {
		TaobaoRefundSubOrderVO vo = new TaobaoRefundSubOrderVO();
		vo.setAmount(po.getAmount());
		vo.setOrderIdFromDownstreamBuyer(po.getSourceOrderId());
		vo.setRefundOrderId(po.getRefundOrderId());
		vo.setRefundOrderDateTime(po.getRefundCreateTime());
		vo.setRefundOrderDateTimeStr(LocalDateTimeHandler.dateToStr(po.getRefundCreateTime()));
		vo.setRemark(po.getRemark());
		return vo;
	}

	private List<TaobaoOfferStatisticsRowVO> fillRefundOrders(List<TaobaoOfferStatisticsRowVO> statisticsList,
			List<Long> buyerOrderIdList) {
		TaobaoRefundOrderFromDownstreamBuyerExample refundOrderExample = new TaobaoRefundOrderFromDownstreamBuyerExample();
		refundOrderExample.createCriteria().andSourceOrderIdIn(buyerOrderIdList).andIsDeleteEqualTo(false);
		List<TaobaoRefundOrderFromDownstreamBuyer> refundOrderList = refundOrderFromDownstreamBuyerMapper
				.selectByExample(refundOrderExample);
		Map<Long, List<TaobaoRefundOrderFromDownstreamBuyer>> refundOrderMap = new HashMap<>();
		for (int i = 0; i < refundOrderList.size(); i++) {
			TaobaoRefundOrderFromDownstreamBuyer refundOrder = refundOrderList.get(i);
			if (!refundOrderMap.containsKey(refundOrder.getSourceOrderId())) {
				List<TaobaoRefundOrderFromDownstreamBuyer> orderList = new ArrayList<>();
				orderList.add(refundOrder);
				refundOrderMap.put(refundOrder.getSourceOrderId(), orderList);
			} else {
				refundOrderMap.get(refundOrder.getSourceOrderId()).add(refundOrder);
			}
		}

		for (int statisticsRowIndex = 0; statisticsRowIndex < statisticsList.size(); statisticsRowIndex++) {
			TaobaoOfferStatisticsRowVO rowVO = statisticsList.get(statisticsRowIndex);
			List<TaobaoRefundSubOrderVO> refundOrderVoList = new ArrayList<>();
			List<TaobaoRefundOrderFromDownstreamBuyer> subRefundOrderList = refundOrderMap
					.get(rowVO.getBuyerOrderVO().getOrderID());
			BigDecimal refundOrderAmountTotal = BigDecimal.ZERO;
			if (subRefundOrderList != null && subRefundOrderList.size() > 0) {
				for (int refundOrderIndex = 0; refundOrderIndex < subRefundOrderList.size(); refundOrderIndex++) {
					TaobaoRefundOrderFromDownstreamBuyer refundOrder = subRefundOrderList.get(refundOrderIndex);
					refundOrderVoList.add(refundOrderFromDownstreamBuyerToVo(refundOrder));
					refundOrderAmountTotal = refundOrderAmountTotal.add(refundOrder.getAmount());
				}
				rowVO.setRefundOrderList(refundOrderVoList);
			}
			rowVO.setTotalRefundAmount(refundOrderAmountTotal);
		}
		return statisticsList;
	}
}