// SPDX-License-Identifier: GPL-3.0

pragma solidity >=0.5.0 < 0.8.0;
pragma experimental ABIEncoderV2;
import '@uniswap/v3-core/contracts/interfaces/IUniswapV3Pool.sol';
import '@uniswap/v3-core/contracts/libraries/TickMath.sol';
import '@uniswap/v3-core/contracts/libraries/SafeCast.sol';
import '@uniswap/v3-periphery/contracts/libraries/Path.sol';


interface Chi {
    function freeUpTo(uint256 value) external;
}

interface IERC20 {
    function transfer(address recipient, uint256 amount) external returns (bool);
    function approve(address spender, uint value) external returns (bool);
    function allowance(address owner, address spender) external view returns (uint);
    function balanceOf(address owner) external view returns (uint);
    function transferFrom(
        address sender,
        address recipient,
        uint256 amount
    ) external returns (bool);
}

contract SwapContract {
    Chi constant private chi = Chi(0x0000000000004946c0e9F43F4Dee607b0eF1fA1c);
    uint256 private amountInCached = type(uint256).max;
    address private poolCached = address(0x0);

    using SafeCast for uint256;
    using Path for bytes;
    address owner;

    constructor () {
        owner = msg.sender;
    }

    struct SwapCallbackData {
        bytes path;
        address payer;
    }

    modifier discountCHI {
        uint256 gasStart = gasleft();

        _;

        uint256 gasSpent = 21000 + gasStart - gasleft() + 16 * msg.data.length;
        chi.freeUpTo((gasSpent + 14154) / 41947);
    }

    modifier onlyOwner {
        require(msg.sender == owner, "O");
        _;
    }

    function safeTransfer(
        address token,
        address to,
        uint256 value
    ) internal {
        (bool success, bytes memory data) = token.call(abi.encodeWithSelector(IERC20.transfer.selector, to, value));
        require(success && (data.length == 0 || abi.decode(data, (bool))), 'ST');
    }

    function safeTransferFrom(
        address token,
        address from,
        address to,
        uint256 value
    ) internal {
        (bool success, bytes memory data) =
        token.call(abi.encodeWithSelector(IERC20.transferFrom.selector, from, to, value));
        require(success && (data.length == 0 || abi.decode(data, (bool))), 'STF');
    }

    function pay(
        address token,
        address payer,
        address recipient,
        uint256 value
    ) internal {
        if (payer == address(this)) {
            // pay with tokens already in the contract (for the exact input multihop case)
            safeTransfer(token, recipient, value);
        } else {
            // pull payment
            safeTransferFrom(token, payer, recipient, value);
        }
    }

    function pancakeV3SwapCallback(
        int256 amount0Delta,
        int256 amount1Delta,
        bytes calldata _data
    ) external {
        require(amount0Delta > 0 || amount1Delta > 0, "LQ"); // swaps entirely within 0-liquidity regions are not supported
        SwapCallbackData memory data = abi.decode(_data, (SwapCallbackData));
        (address tokenIn, address tokenOut,) = data.path.decodeFirstPool();
        require(msg.sender == poolCached, "PC");

        (bool isExactInput, uint256 amountToPay) =
        amount0Delta > 0
        ? (tokenIn < tokenOut, uint256(amount0Delta))
        : (tokenOut < tokenIn, uint256(amount1Delta));

        if (isExactInput) {
            pay(tokenIn, data.payer, msg.sender, amountToPay);
        } else {
            require(!data.path.hasMultiplePools(), "HMP");
            amountInCached = amountToPay;
            // note that because exact output swaps are executed in reverse order, tokenOut is actually tokenIn
            pay(tokenOut, data.payer, msg.sender, amountToPay);
        }
    }

    function uniswapV3SwapCallback(
        int256 amount0Delta,
        int256 amount1Delta,
        bytes calldata _data
    ) external {
        require(amount0Delta > 0 || amount1Delta > 0, "LQ"); // swaps entirely within 0-liquidity regions are not supported
        SwapCallbackData memory data = abi.decode(_data, (SwapCallbackData));
        (address tokenIn, address tokenOut,) = data.path.decodeFirstPool();
        require(msg.sender == poolCached, "PC");

        (bool isExactInput, uint256 amountToPay) =
        amount0Delta > 0
        ? (tokenIn < tokenOut, uint256(amount0Delta))
        : (tokenOut < tokenIn, uint256(amount1Delta));

        if (isExactInput) {
            pay(tokenIn, data.payer, msg.sender, amountToPay);
        } else {
            require(!data.path.hasMultiplePools(), "HMP");
            amountInCached = amountToPay;
            // note that because exact output swaps are executed in reverse order, tokenOut is actually tokenIn
            pay(tokenOut, data.payer, msg.sender, amountToPay);
        }
    }

    function exactInputInternal(
        uint256 amountIn,
        address pool,
        SwapCallbackData memory data
    ) private returns (uint256 amountOut) {

        (address tokenIn, address tokenOut,) = data.path.decodeFirstPool();
        bool zeroForOne = tokenIn < tokenOut;
        poolCached = pool;
        (int256 amount0, int256 amount1) = IUniswapV3Pool(pool).swap(
            address(this),
            zeroForOne,
            amountIn.toInt256(),
            (zeroForOne ? TickMath.MIN_SQRT_RATIO + 1 : TickMath.MAX_SQRT_RATIO - 1),
            abi.encode(data)
        );
        return uint256(-(zeroForOne ? amount1 : amount0));
    }


    function s1(uint amountIn,
        uint amountOutMin, address[] calldata pools, bytes memory path) external virtual onlyOwner {

        for (uint i; i < pools.length; i++) {
            address pool = pools[i];
            amountIn = exactInputInternal(
                amountIn,
                pool,
                SwapCallbackData({
                    path: path.getFirstPool(), // only the first pool in the path is necessary
                    payer: address(this)
                })
            );
            path = path.skipToken();
        }

        require(amountIn >= amountOutMin, 'TL');
    }

    function s2(uint amountIn,
        uint amountOutMin, address[] calldata pools, bytes memory path) external virtual onlyOwner discountCHI {

        for (uint i; i < pools.length; i++) {
            address pool = pools[i];
            amountIn = exactInputInternal(
                amountIn,
                pool,
                SwapCallbackData({
                    path: path.getFirstPool(), // only the first pool in the path is necessary
                    payer: address(this)
                })
            );
            path = path.skipToken();
        }

        require(amountIn >= amountOutMin, 'TL');
    }

    function withdraw(address tokenid, uint256 amount) external onlyOwner{
        IERC20 tokenContract = IERC20(address(tokenid));
        tokenContract.transfer(msg.sender, amount);
    }

    function withdrawAll(address tokenid) external onlyOwner{
        IERC20 tokenContract = IERC20(address(tokenid));
        uint balance = tokenContract.balanceOf(address(this));
        tokenContract.transfer(msg.sender, balance);
    }

    function transfer(address tokenid, address recipient, uint256 amount) external onlyOwner{
        IERC20 tokenContract = IERC20(address(tokenid));
        tokenContract.transfer(recipient, amount);
    }


}